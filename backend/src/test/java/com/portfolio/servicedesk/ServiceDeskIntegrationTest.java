package com.portfolio.servicedesk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:servicedesk_test_db;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.jwt.secret=dGhpcy1pcy1hLXJhbmRvbS10ZXN0LWp3dC1zZWNyZXQta2V5LTM2LWJ5dGVzLTEyMzQ=",
        "app.bootstrap.admin-email=admin@test.local",
        "app.bootstrap.admin-password=AdminStrong123!",
        "app.bootstrap.agent-email=agent1@test.local",
        "app.bootstrap.agent-password=AgentStrong123!"
})
class ServiceDeskIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String login(String email, String password) throws Exception {
        String res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(res).get("token").asText();
    }

    private String registerCustomer(String name, String email, String password) throws Exception {
        String res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(res).get("token").asText();
    }

    @Test
    void fullTicketLifecycleWithRbacInternalNotesAuditAndDashboard() throws Exception {
        String customerToken = registerCustomer("Alice Client", "alice-" + UUID.randomUUID() + "@test.local", "CustomerPass123!");
        String otherCustomerToken = registerCustomer("Bob Client", "bob-" + UUID.randomUUID() + "@test.local", "CustomerPass123!");
        String agentToken = login("agent1@test.local", "AgentStrong123!");
        String adminToken = login("admin@test.local", "AdminStrong123!");

        // Customer cannot access dashboard or queue
        mockMvc.perform(get("/api/dashboard/summary").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tickets/queue").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // Customer opens ticket
        String createdJson = mockMvc.perform(post("/api/tickets")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"VPN drops every hour","description":"Disconnects on macOS","category":"NETWORK","priority":"URGENT"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticket.status").value("OPEN"))
                .andExpect(jsonPath("$.ticket.slaStatus").value("ON_TRACK"))
                .andExpect(jsonPath("$.auditLogs[0].action").value("CREATED"))
                .andReturn().getResponse().getContentAsString();

        String ticketId = objectMapper.readTree(createdJson).get("ticket").get("id").asText();

        // Another customer cannot read Alice's ticket
        mockMvc.perform(get("/api/tickets/" + ticketId)
                        .header("Authorization", "Bearer " + otherCustomerToken))
                .andExpect(status().isForbidden());

        // Agent sees ticket in queue and claims it
        mockMvc.perform(get("/api/tickets/queue")
                        .header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + ticketId + "')]").exists());

        mockMvc.perform(post("/api/tickets/" + ticketId + "/claim")
                        .header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.status").value("IN_PROGRESS"));

        // Agent posts internal note + public reply
        mockMvc.perform(post("/api/tickets/" + ticketId + "/comments")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Checked VPN gateway logs\",\"internalNote\":true}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/tickets/" + ticketId + "/comments")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Please update your VPN profile\",\"internalNote\":false}"))
                .andExpect(status().isCreated());

        // Customer sees only public comment (internal note hidden) and sanitized audit log (S1)
        String customerView = mockMvc.perform(get("/api/tickets/" + ticketId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode customerNode = objectMapper.readTree(customerView);
        JsonNode comments = customerNode.get("comments");
        assertThat(comments).hasSize(1);
        assertThat(comments.get(0).get("internalNote").asBoolean()).isFalse();

        // Agent resolves with private status note; customer closes it
        mockMvc.perform(patch("/api/tickets/" + ticketId + "/status")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\",\"note\":\"Internal root-cause: gateway-secret-node-7\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.slaStatus").value("MET"));

        // Verify customer audit view hides INTERNAL_NOTE_ADDED, agent email, and private status note
        String customerAfterResolve = mockMvc.perform(get("/api/tickets/" + ticketId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String auditJson = objectMapper.readTree(customerAfterResolve).get("auditLogs").toString();
        assertThat(auditJson).doesNotContain("INTERNAL_NOTE_ADDED");
        assertThat(auditJson).doesNotContain("agent1@test.local");
        assertThat(auditJson).doesNotContain("gateway-secret-node-7");
        assertThat(auditJson).contains("Support Team");

        mockMvc.perform(patch("/api/tickets/" + ticketId + "/status")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\",\"note\":\"Confirmed fixed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.status").value("CLOSED"));

        // Closed ticket cannot be reopened or commented on (S3)
        mockMvc.perform(patch("/api/tickets/" + ticketId + "/status")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\",\"note\":\"Trying to reopen\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/tickets/" + ticketId + "/comments")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Late comment on closed ticket\",\"internalNote\":false}"))
                .andExpect(status().isConflict());

        // Staff still sees full audit log including INTERNAL_NOTE_ADDED (6 entries)
        mockMvc.perform(get("/api/tickets/" + ticketId)
                        .header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auditLogs.length()").value(6));

        // Dashboard reflects summary for admin
        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTickets").isNumber())
                .andExpect(jsonPath("$.closedCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    void loginRateLimiterBlocksAfterFiveFailedAttempts() throws Exception {
        String email = "ratelimit-" + UUID.randomUUID() + "@test.local";
        registerCustomer("Rate Limited", email, "ValidPass123!");

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"WrongPass123!\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"WrongPass123!\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void ticketListSupportsPaginationBeyondTwentyItems() throws Exception {
        String custToken = registerCustomer("Many Tickets", "many-" + UUID.randomUUID() + "@test.local", "CustomerPass123!");
        for (int i = 1; i <= 23; i++) {
            mockMvc.perform(post("/api/tickets")
                            .header("Authorization", "Bearer " + custToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Ticket #" + i + "\",\"description\":\"Desc\",\"category\":\"OPS\",\"priority\":\"MEDIUM\"}"))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/tickets?page=0&size=20")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(20))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.totalElements").value(23));

        mockMvc.perform(get("/api/tickets?page=1&size=20")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(3));
    }

    @Test
    void concurrentClaimsByTwoAgentsAllowOnlyOneOwner() throws Exception {
        String adminToken = login("admin@test.local", "AdminStrong123!");
        String agent1Token = login("agent1@test.local", "AgentStrong123!");

        String agent2Email = "agent2-" + UUID.randomUUID() + "@test.local";
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Second Agent\",\"email\":\"" + agent2Email + "\",\"password\":\"AgentPass123!\",\"role\":\"AGENT\"}"))
                .andExpect(status().isCreated());
        String agent2Token = login(agent2Email, "AgentPass123!");

        String custToken = registerCustomer("Carol", "carol-" + UUID.randomUUID() + "@test.local", "CustomerPass123!");
        String createdJson = mockMvc.perform(post("/api/tickets")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Email sync failed","description":"IMAP error","category":"MAIL","priority":"HIGH"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String ticketId = objectMapper.readTree(createdJson).get("ticket").get("id").asText();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> tasks = List.of(
                    () -> mockMvc.perform(post("/api/tickets/" + ticketId + "/claim")
                            .header("Authorization", "Bearer " + agent1Token)).andReturn().getResponse().getStatus(),
                    () -> mockMvc.perform(post("/api/tickets/" + ticketId + "/claim")
                            .header("Authorization", "Bearer " + agent2Token)).andReturn().getResponse().getStatus()
            );
            List<Future<Integer>> futures = pool.invokeAll(tasks);
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rejectsNulAndControlCharsInFreeTextFieldsWith400() throws Exception {
        // Register with NUL in fullName -> 400
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Bad\\u0000Name\",\"email\":\"nul-" + UUID.randomUUID() + "@test.local\",\"password\":\"CustomerPass123!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").exists());

        String custToken = registerCustomer("Clean User", "clean-" + UUID.randomUUID() + "@test.local", "CustomerPass123!");

        // Create ticket with NUL in title or description -> 400
        mockMvc.perform(post("/api/tickets")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Bad\\u0000Title\",\"description\":\"Valid desc\",\"category\":\"OPS\",\"priority\":\"LOW\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());

        mockMvc.perform(post("/api/tickets")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Valid title\",\"description\":\"Line1\\u0000Line2\",\"category\":\"OPS\",\"priority\":\"LOW\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.description").exists());

        // Valid ticket with \n, \r, \t still succeeds
        String createdJson = mockMvc.perform(post("/api/tickets")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Multiline OK\",\"description\":\"Line 1\\r\\n\\tLine 2\",\"category\":\"OPS\",\"priority\":\"LOW\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String ticketId = objectMapper.readTree(createdJson).get("ticket").get("id").asText();

        // Comment with NUL -> 400
        mockMvc.perform(post("/api/tickets/" + ticketId + "/comments")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Comment\\u0000text\",\"internalNote\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.body").exists());
    }
}
