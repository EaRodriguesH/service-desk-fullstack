package com.portfolio.servicedesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:servicedesk_untrusted_proxy_db;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.jwt.secret=dGhpcy1pcy1hLXJhbmRvbS10ZXN0LWp3dC1zZWNyZXQta2V5LTM2LWJ5dGVzLTEyMzQ=",
        "app.bootstrap.admin-email=admin@test.local",
        "app.bootstrap.admin-password=AdminStrong123!",
        "app.bootstrap.agent-email=agent1@test.local",
        "app.bootstrap.agent-password=AgentStrong123!",
        "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.remote-ip-header=X-Forwarded-For",
        // Deliberately excludes 127.0.0.1 / ::1 so the local test client is treated as an untrusted origin
        "server.tomcat.remoteip.internal-proxies=198\\.51\\.100\\.1"
})
class LoginRateLimitUntrustedProxyIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void untrustedOriginCannotSpoofXForwardedForToBypassRateLimit() {
        String email = "spoof-user-" + UUID.randomUUID() + "@test.local";
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> reg = restTemplate.postForEntity(
                "/api/auth/register",
                new HttpEntity<>("{\"fullName\":\"Spoof Target\",\"email\":\"" + email + "\",\"password\":\"ValidPass123!\"}", jsonHeaders),
                String.class);
        assertThat(reg.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // Attacker sends a different spoofed X-Forwarded-For on every failed attempt from an untrusted peer (127.0.0.1)
        for (int i = 1; i <= 5; i++) {
            ResponseEntity<String> res = postLogin(email, "WrongPass123!", "203.0.113." + i);
            assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        // 6th attempt with yet another spoofed IP MUST still be blocked (429) because Tomcat ignores untrusted X-Forwarded-For
        ResponseEntity<String> blocked = postLogin(email, "WrongPass123!", "203.0.113.99");
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    private ResponseEntity<String> postLogin(String email, String password, String spoofedForwardedFor) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Forwarded-For", spoofedForwardedFor);
        return restTemplate.postForEntity(
                "/api/auth/login",
                new HttpEntity<>("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", headers),
                String.class);
    }
}
