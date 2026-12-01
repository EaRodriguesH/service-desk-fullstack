package com.portfolio.servicedesk.security;

import com.portfolio.servicedesk.domain.Role;

import java.util.UUID;

public record AuthenticatedUser(
        UUID id,
        String email,
        String fullName,
        Role role
) {
}
