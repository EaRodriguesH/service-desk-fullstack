package com.portfolio.servicedesk.web;

import com.portfolio.servicedesk.domain.Role;
import com.portfolio.servicedesk.domain.SlaStatus;
import com.portfolio.servicedesk.domain.TicketPriority;
import com.portfolio.servicedesk.domain.TicketStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ServiceDeskDtos {

    private ServiceDeskDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 120) @NoControlChars String fullName,
            @NotBlank @Email @Size(max = 160) @NoControlChars String email,
            @NotBlank @Size(min = 8, max = 72) String password
    ) {
    }

    public record CreateUserRequest(
            @NotBlank @Size(max = 120) @NoControlChars String fullName,
            @NotBlank @Email @Size(max = 160) @NoControlChars String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotNull Role role
    ) {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {
    }

    public record UserSummary(
            UUID id,
            String fullName,
            String email,
            Role role
    ) {
    }

    public record AuthResponse(
            String token,
            UserSummary user
    ) {
    }

    public record CreateTicketRequest(
            @NotBlank @Size(max = 160) @NoControlChars String title,
            @NotBlank @Size(max = 2000) @NoControlChars String description,
            @NotBlank @Size(max = 40) @NoControlChars String category,
            @NotNull TicketPriority priority
    ) {
    }

    public record AssignTicketRequest(
            @NotNull UUID assigneeId
    ) {
    }

    public record UpdateStatusRequest(
            @NotNull TicketStatus status,
            @Size(max = 400) @NoControlChars String note
    ) {
    }

    public record AddCommentRequest(
            @NotBlank @Size(max = 2000) @NoControlChars String body,
            boolean internalNote
    ) {
    }

    public record TicketSummaryResponse(
            UUID id,
            String code,
            String title,
            String category,
            TicketPriority priority,
            TicketStatus status,
            SlaStatus slaStatus,
            Instant slaDueAt,
            UUID requesterId,
            String requesterName,
            UUID assigneeId,
            String assigneeName,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CommentResponse(
            UUID id,
            UUID authorId,
            String authorName,
            Role authorRole,
            String body,
            boolean internalNote,
            Instant createdAt
    ) {
    }

    public record AuditLogResponse(
            UUID id,
            String actorEmail,
            String actorRole,
            String action,
            String details,
            Instant occurredAt
    ) {
    }

    public record TicketDetailResponse(
            TicketSummaryResponse ticket,
            String description,
            Instant resolvedAt,
            List<CommentResponse> comments,
            List<AuditLogResponse> auditLogs
    ) {
    }

    public record AgentWorkload(
            UUID agentId,
            String agentName,
            long activeTickets,
            long breachedTickets
    ) {
    }

    public record DashboardSummaryResponse(
            long totalTickets,
            long openCount,
            long inProgressCount,
            long waitingCustomerCount,
            long resolvedCount,
            long closedCount,
            long unassignedCount,
            long slaBreachedCount,
            long slaAtRiskCount,
            double slaCompliancePercent,
            List<AgentWorkload> workloadByAgent
    ) {
    }
}
