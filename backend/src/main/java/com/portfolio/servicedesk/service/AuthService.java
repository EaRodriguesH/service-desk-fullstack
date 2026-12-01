package com.portfolio.servicedesk.service;

import com.portfolio.servicedesk.domain.Role;
import com.portfolio.servicedesk.domain.UserEntity;
import com.portfolio.servicedesk.repository.UserRepository;
import com.portfolio.servicedesk.security.JwtService;
import com.portfolio.servicedesk.security.LoginAttemptService;
import com.portfolio.servicedesk.web.ApiException;
import com.portfolio.servicedesk.web.ServiceDeskDtos;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttemptService;
    private final Clock clock;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       LoginAttemptService loginAttemptService,
                       Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginAttemptService = loginAttemptService;
        this.clock = clock;
    }

    @Transactional
    public ServiceDeskDtos.AuthResponse registerCustomer(ServiceDeskDtos.RegisterRequest request) {
        UserEntity user = createUserInternal(request.fullName(), request.email(), request.password(), Role.CUSTOMER);
        String token = jwtService.generateToken(user);
        return new ServiceDeskDtos.AuthResponse(token, toSummary(user));
    }

    @Transactional
    public ServiceDeskDtos.UserSummary createUser(ServiceDeskDtos.CreateUserRequest request) {
        UserEntity user = createUserInternal(request.fullName(), request.email(), request.password(), request.role());
        return toSummary(user);
    }

    @Transactional(readOnly = true)
    public ServiceDeskDtos.AuthResponse login(ServiceDeskDtos.LoginRequest request, String clientIp) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        long retryAfter = loginAttemptService.retryAfterSecondsIfBlocked(clientIp, email);
        if (retryAfter > 0) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too Many Login Attempts",
                    "Too many failed login attempts. Try again in " + retryAfter + " seconds.");
        }

        UserEntity user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginAttemptService.recordFailure(clientIp, email);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid Credentials", "Invalid email or password");
        }
        loginAttemptService.recordSuccess(clientIp, email);
        String token = jwtService.generateToken(user);
        return new ServiceDeskDtos.AuthResponse(token, toSummary(user));
    }

    @Transactional(readOnly = true)
    public List<ServiceDeskDtos.UserSummary> listAgents() {
        return userRepository.findByRoleInOrderByFullNameAsc(List.of(Role.AGENT, Role.ADMIN))
                .stream()
                .map(this::toSummary)
                .toList();
    }

    private UserEntity createUserInternal(String fullName, String email, String password, Role role) {
        int byteLen = password.getBytes(StandardCharsets.UTF_8).length;
        if (byteLen < 8 || byteLen > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid Password", "Password must be between 8 and 72 UTF-8 bytes");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByEmailIgnoreCase(normalizedEmail).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Email Already Registered", "Email is already in use");
        }
        try {
            UserEntity user = new UserEntity(
                    UUID.randomUUID(),
                    fullName.trim(),
                    normalizedEmail,
                    passwordEncoder.encode(password),
                    role,
                    clock.instant()
            );
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "Email Already Registered", "Email is already in use");
        }
    }

    private ServiceDeskDtos.UserSummary toSummary(UserEntity u) {
        return new ServiceDeskDtos.UserSummary(u.getId(), u.getFullName(), u.getEmail(), u.getRole());
    }
}
