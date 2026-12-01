package com.portfolio.servicedesk.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "ticket_audit_logs")
public class TicketAuditLogEntity {

    @Id
    private UUID id;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "actor_email", nullable = false, length = 160)
    private String actorEmail;

    @Column(name = "actor_role", nullable = false, length = 20)
    private String actorRole;

    @Column(name = "action", nullable = false, length = 40)
    private String action;

    @Column(name = "details", nullable = false, length = 600)
    private String details;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected TicketAuditLogEntity() {
    }

    public TicketAuditLogEntity(UUID ticketId, UUID actorId, String actorEmail, Role actorRole,
                                String action, String details, Instant now) {
        this.id = UUID.randomUUID();
        this.ticketId = ticketId;
        this.actorId = actorId;
        this.actorEmail = actorEmail;
        this.actorRole = actorRole.name();
        this.action = action;
        this.details = details.length() > 600 ? details.substring(0, 600) : details;
        this.occurredAt = now.truncatedTo(ChronoUnit.MILLIS);
    }

    public UUID getId() { return id; }
    public UUID getTicketId() { return ticketId; }
    public UUID getActorId() { return actorId; }
    public String getActorEmail() { return actorEmail; }
    public String getActorRole() { return actorRole; }
    public String getAction() { return action; }
    public String getDetails() { return details; }
    public Instant getOccurredAt() { return occurredAt; }
}
