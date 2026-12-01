package com.portfolio.servicedesk.security;

import com.portfolio.servicedesk.domain.Role;
import com.portfolio.servicedesk.domain.UserEntity;
import com.portfolio.servicedesk.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;

@Component
public class BootstrapUsersRunner implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(BootstrapUsersRunner.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String adminEmail;
    private final String adminPassword;
    private final String agentEmail;
    private final String agentPassword;

    public BootstrapUsersRunner(UserRepository userRepository,
                                PasswordEncoder passwordEncoder,
                                Clock clock,
                                @Value("${app.bootstrap.admin-email:}") String adminEmail,
                                @Value("${app.bootstrap.admin-password:}") String adminPassword,
                                @Value("${app.bootstrap.agent-email:}") String agentEmail,
                                @Value("${app.bootstrap.agent-password:}") String agentPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.agentEmail = agentEmail;
        this.agentPassword = agentPassword;
    }

    @Override
    public void afterPropertiesSet() {
        bootstrapIfConfigured("Admin User", adminEmail, adminPassword, Role.ADMIN);
        bootstrapIfConfigured("Support Agent", agentEmail, agentPassword, Role.AGENT);
    }

    private void bootstrapIfConfigured(String fullName, String email, String password, Role role) {
        if ((email == null || email.isBlank()) && (password == null || password.isBlank())) {
            return;
        }
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            throw new IllegalStateException("Both email and password must be provided for bootstrap " + role);
        }
        if (password.contains("REPLACE_WITH") || (password.startsWith("<") && password.endsWith(">"))) {
            throw new IllegalStateException("Bootstrap password for " + role + " must not be a placeholder");
        }
        int utf8Bytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (utf8Bytes < 8 || utf8Bytes > 72) {
            throw new IllegalStateException("Bootstrap password for " + role + " must be 8..72 UTF-8 bytes");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByEmailIgnoreCase(normalizedEmail).isEmpty()) {
            userRepository.save(new UserEntity(
                    UUID.randomUUID(),
                    fullName,
                    normalizedEmail,
                    passwordEncoder.encode(password),
                    role,
                    clock.instant()
            ));
            log.info("Bootstrapped {} account {}", role, normalizedEmail);
        }
    }
}
