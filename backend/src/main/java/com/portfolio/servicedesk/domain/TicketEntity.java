package com.portfolio.servicedesk.domain;

import jakarta.persistence.*;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "tickets")
public class TicketEntity {

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 24)
    private String code;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "description", nullable = false, length = 2000)
    private String description;

    @Column(name = "category", nullable = false, length = 40)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 16)
    private TicketPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private TicketStatus status;

    @Column(name = "requester_id", nullable = false)
    private UUID requesterId;

    @Column(name = "assignee_id")
    private UUID assigneeId;

    @Column(name = "sla_due_at", nullable = false)
    private Instant slaDueAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TicketEntity() {
    }

    public TicketEntity(UUID id, String code, String title, String description, String category,
                        TicketPriority priority, UUID requesterId, Instant now) {
        Instant truncated = now.truncatedTo(ChronoUnit.MILLIS);
        this.id = id;
        this.code = code;
        this.title = title;
        this.description = description;
        this.category = category;
        this.priority = priority;
        this.status = TicketStatus.OPEN;
        this.requesterId = requesterId;
        this.createdAt = truncated;
        this.updatedAt = truncated;
        this.slaDueAt = truncated.plus(priority.getSlaDuration());
    }

    public SlaStatus computeSlaStatus(Instant now) {
        if (status == TicketStatus.RESOLVED || status == TicketStatus.CLOSED) {
            Instant completion = resolvedAt != null ? resolvedAt : updatedAt;
            return completion.isAfter(slaDueAt) ? SlaStatus.BREACHED : SlaStatus.MET;
        }
        if (now.isAfter(slaDueAt)) {
            return SlaStatus.BREACHED;
        }
        Duration total = Duration.between(createdAt, slaDueAt);
        Duration remaining = Duration.between(now, slaDueAt);
        long riskThresholdMillis = Math.min(Duration.ofHours(1).toMillis(), total.toMillis() / 4);
        if (remaining.toMillis() <= riskThresholdMillis) {
            return SlaStatus.AT_RISK;
        }
        return SlaStatus.ON_TRACK;
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getCategory() { return category; }
    public TicketPriority getPriority() { return priority; }
    public TicketStatus getStatus() { return status; }
    public UUID getRequesterId() { return requesterId; }
    public UUID getAssigneeId() { return assigneeId; }
    public Instant getSlaDueAt() { return slaDueAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void assignTo(UUID agentId, Instant now) {
        this.assigneeId = agentId;
        if (this.status == TicketStatus.OPEN) {
            this.status = TicketStatus.IN_PROGRESS;
        }
        this.updatedAt = now.truncatedTo(ChronoUnit.MILLIS);
    }

    public void changeStatus(TicketStatus newStatus, Instant now) {
        Instant truncated = now.truncatedTo(ChronoUnit.MILLIS);
        this.status = newStatus;
        if (newStatus == TicketStatus.RESOLVED) {
            this.resolvedAt = truncated;
        } else if (newStatus == TicketStatus.OPEN || newStatus == TicketStatus.IN_PROGRESS || newStatus == TicketStatus.WAITING_CUSTOMER) {
            this.resolvedAt = null;
        }
        this.updatedAt = truncated;
    }
}
