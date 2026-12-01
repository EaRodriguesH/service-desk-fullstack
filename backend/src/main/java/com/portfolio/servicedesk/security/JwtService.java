package com.portfolio.servicedesk.security;

import com.portfolio.servicedesk.domain.Role;
import com.portfolio.servicedesk.domain.UserEntity;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey secretKey;
    private final String issuer;
    private final long expirationMinutes;
    private final Clock clock;

    public JwtService(@Value("${app.jwt.secret}") String rawSecret,
                      @Value("${app.jwt.issuer:service-desk-api}") String issuer,
                      @Value("${app.jwt.expiration-minutes:480}") long expirationMinutes,
                      Clock clock) {
        this.secretKey = parseAndValidateKey(rawSecret);
        this.issuer = issuer;
        this.expirationMinutes = expirationMinutes;
        this.clock = clock;
    }

    public String generateToken(UserEntity user) {
        Instant now = clock.instant();
        Instant exp = now.plus(expirationMinutes, ChronoUnit.MINUTES);
        return Jwts.builder()
                .issuer(issuer)
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public AuthenticatedUser parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();

        UUID id = UUID.fromString(claims.getSubject());
        String email = claims.get("email", String.class);
        String name = claims.get("name", String.class);
        Role role = Role.valueOf(claims.get("role", String.class));
        return new AuthenticatedUser(id, email, name, role);
    }

    private SecretKey parseAndValidateKey(String raw) {
        if (raw == null || raw.isBlank() || raw.contains("REPLACE_WITH")) {
            throw new IllegalStateException("JWT_SECRET must be set to a Base64-encoded secret of at least 32 random bytes");
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(raw.trim());
        } catch (IllegalArgumentException ex) {
            decoded = raw.trim().getBytes(StandardCharsets.UTF_8);
        }
        if (decoded.length < 32) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes");
        }
        Set<Byte> distinct = new HashSet<>();
        for (byte b : decoded) {
            distinct.add(b);
        }
        if (distinct.size() < 4) {
            throw new IllegalStateException("JWT_SECRET has insufficient entropy (at least 4 distinct byte values required)");
        }
        return Keys.hmacShaKeyFor(decoded);
    }
}
