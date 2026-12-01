package com.portfolio.servicedesk.web;

import com.portfolio.servicedesk.security.AuthenticatedUser;
import com.portfolio.servicedesk.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceDeskDtos.AuthResponse register(@Valid @RequestBody ServiceDeskDtos.RegisterRequest request) {
        return authService.registerCustomer(request);
    }

    @PostMapping("/auth/login")
    public ServiceDeskDtos.AuthResponse login(@Valid @RequestBody ServiceDeskDtos.LoginRequest request,
                                              HttpServletRequest httpRequest) {
        return authService.login(request, httpRequest.getRemoteAddr());
    }

    @GetMapping("/auth/me")
    public ServiceDeskDtos.UserSummary me(@AuthenticationPrincipal AuthenticatedUser user) {
        return new ServiceDeskDtos.UserSummary(user.id(), user.fullName(), user.email(), user.role());
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceDeskDtos.UserSummary createUser(@Valid @RequestBody ServiceDeskDtos.CreateUserRequest request) {
        return authService.createUser(request);
    }

    @GetMapping("/users/agents")
    public List<ServiceDeskDtos.UserSummary> listAgents() {
        return authService.listAgents();
    }
}
