package com.portfolio.servicedesk;

import com.portfolio.servicedesk.domain.Role;
import com.portfolio.servicedesk.domain.UserEntity;
import com.portfolio.servicedesk.security.AuthenticatedUser;
import com.portfolio.servicedesk.security.JwtService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceUnitTest {

    @Test
    void rejectsShortOrLowEntropySecrets() {
        Clock fixed = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
        String allZeros = Base64.getEncoder().encodeToString(new byte[32]);

        assertThatThrownBy(() -> new JwtService("short", "service-desk-api", 60, fixed))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService(allZeros, "service-desk-api", 60, fixed))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("entropy");
    }

    @Test
    void generatesAndParsesValidToken() {
        Clock fixed = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
        String secret = "dGhpcy1pcy1hLXJhbmRvbS10ZXN0LWp3dC1zZWNyZXQta2V5LTM2LWJ5dGVzLTEyMzQ=";
        JwtService jwt = new JwtService(secret, "service-desk-api", 60, fixed);
        UserEntity user = new UserEntity(UUID.randomUUID(), "Ana Admin", "ana@test.local", "hash", Role.ADMIN, fixed.instant());

        String token = jwt.generateToken(user);
        AuthenticatedUser parsed = jwt.parseToken(token);
        assertThat(parsed.id()).isEqualTo(user.getId());
        assertThat(parsed.email()).isEqualTo("ana@test.local");
        assertThat(parsed.role()).isEqualTo(Role.ADMIN);
    }
}
