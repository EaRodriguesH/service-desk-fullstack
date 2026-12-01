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
        "spring.datasource.url=jdbc:h2:mem:servicedesk_trusted_proxy_db;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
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
        "server.tomcat.remoteip.internal-proxies=127\\.0\\.0\\.1|::1|0:0:0:0:0:0:0:1"
})
class LoginRateLimitTrustedProxyIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void distinctOriginsBehindTrustedProxyDoNotBlockEachOther() {
        String email = "proxy-user-" + UUID.randomUUID() + "@test.local";
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> reg = restTemplate.postForEntity(
                "/api/auth/register",
                new HttpEntity<>("{\"fullName\":\"Proxy User\",\"email\":\"" + email + "\",\"password\":\"ValidPass123!\"}", jsonHeaders),
                String.class);
        assertThat(reg.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // 5 failed attempts from client A (203.0.113.10) via trusted proxy (127.0.0.1)
        for (int i = 0; i < 5; i++) {
            ResponseEntity<String> res = postLogin(email, "WrongPass123!", "203.0.113.10");
            assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        // 6th attempt from client A is rate-limited (429)
        ResponseEntity<String> blockedA = postLogin(email, "WrongPass123!", "203.0.113.10");
        assertThat(blockedA.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);

        // Client B (203.0.113.20) targeting the SAME email is NOT blocked and succeeds with valid password
        ResponseEntity<String> okB = postLogin(email, "ValidPass123!", "203.0.113.20");
        assertThat(okB.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private ResponseEntity<String> postLogin(String email, String password, String forwardedFor) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Forwarded-For", forwardedFor);
        return restTemplate.postForEntity(
                "/api/auth/login",
                new HttpEntity<>("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", headers),
                String.class);
    }
}
