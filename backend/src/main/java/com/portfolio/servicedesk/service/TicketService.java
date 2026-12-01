package com.portfolio.servicedesk.service;

import com.portfolio.servicedesk.domain.Role;
import com.portfolio.servicedesk.domain.SlaStatus;
import com.portfolio.servicedesk.domain.TicketAuditLogEntity;
import com.portfolio.servicedesk.domain.TicketCommentEntity;
import com.portfolio.servicedesk.domain.TicketEntity;
import com.portfolio.servicedesk.domain.TicketPriority;
import com.portfolio.servicedesk.domain.TicketStatus;
import com.portfolio.servicedesk.domain.UserEntity;
import com.portfolio.servicedesk.repository.TicketAuditLogRepository;
import com.portfolio.servicedesk.repository.TicketCommentRepository;
import com.portfolio.servicedesk.repository.TicketRepository;
import com.portfolio.servicedesk.repository.UserRepository;
import com.portfolio.servicedesk.security.AuthenticatedUser;
import com.portfolio.servicedesk.web.ApiException;
import com.portfolio.servicedesk.web.ServiceDeskDtos;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TicketService {

    private final TicketRepository ticketRepository;
    private final TicketCommentRepository commentRepository;
    private final TicketAuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public TicketService(TicketRepository ticketRepository,
                         TicketCommentRepository commentRepository,
                         TicketAuditLogRepository auditLogRepository,
                         UserRepository userRepository,
                         Clock clock) {
        this.ticketRepository = ticketRepository;
        this.commentRepository = commentRepository;
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional
    public ServiceDeskDtos.TicketDetailResponse createTicket(ServiceDeskDtos.CreateTicketRequest request,
                                                             AuthenticatedUser actor) {
        Instant now = clock.instant();
        UUID id = UUID.randomUUID();
        String code = "SD-" + id.toString().substring(0, 8).toUpperCase();

        TicketEntity ticket = new TicketEntity(
                id,
                code,
                request.title().trim(),
                request.description().trim(),
                request.category().trim(),
                request.priority(),
                actor.id(),
                now
        );
        ticketRepository.save(ticket);

        auditLogRepository.save(new TicketAuditLogEntity(
                id, actor.id(), actor.email(), actor.role(),
                "CREATED",
                "Ticket opened with priority " + ticket.getPriority() + ", SLA due at " + ticket.getSlaDueAt(),
                now
        ));

        return buildDetail(ticket, actor);
    }

    @Transactional(readOnly = true)
    public Page<ServiceDeskDtos.TicketSummaryResponse> listTickets(AuthenticatedUser actor,
                                                                   TicketStatus status,
                                                                   TicketPriority priority,
                                                                   boolean unassignedOnly,
                                                                   int page,
                                                                   int size) {
        if (page < 0 || page > 1000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid Pagination", "page must be between 0 and 1000");
        }
        if (size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid Pagination", "size must be between 1 and 100");
        }
        UUID requesterFilter = actor.role() == Role.CUSTOMER ? actor.id() : null;
        Page<TicketEntity> result = ticketRepository.search(
                requesterFilter, status, priority, unassignedOnly, PageRequest.of(page, size));
        Map<UUID, UserEntity> users = loadUsersFor(result.getContent());
        Instant now = clock.instant();
        return result.map(t -> toSummary(t, users, now));
    }

    @Transactional(readOnly = true)
    public List<ServiceDeskDtos.TicketSummaryResponse> listQueue(boolean unassignedOnly) {
        List<TicketEntity> queue = ticketRepository.findQueue(unassignedOnly);
        Map<UUID, UserEntity> users = loadUsersFor(queue);
        Instant now = clock.instant();
        return queue.stream().map(t -> toSummary(t, users, now)).toList();
    }

    @Transactional(readOnly = true)
    public ServiceDeskDtos.TicketDetailResponse getTicket(UUID ticketId, AuthenticatedUser actor) {
        TicketEntity ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket Not Found", "Ticket not found: " + ticketId));
        enforceAccess(ticket, actor);
        return buildDetail(ticket, actor);
    }

    @Transactional
    public ServiceDeskDtos.TicketDetailResponse claimTicket(UUID ticketId, AuthenticatedUser actor) {
        if (actor.role() == Role.CUSTOMER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Forbidden", "Customers cannot claim tickets");
        }
        TicketEntity ticket = ticketRepository.findByIdForUpdate(ticketId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket Not Found", "Ticket not found: " + ticketId));

        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ApiException(HttpStatus.CONFLICT, "Ticket Closed", "Cannot claim a closed ticket");
        }
        if (ticket.getAssigneeId() != null && !ticket.getAssigneeId().equals(actor.id()) && actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.CONFLICT, "Already Assigned", "Ticket is already assigned to another agent");
        }

        Instant now = clock.instant();
        ticket.assignTo(actor.id(), now);
        ticketRepository.save(ticket);

        auditLogRepository.save(new TicketAuditLogEntity(
                ticket.getId(), actor.id(), actor.email(), actor.role(),
                "CLAIMED",
                "Ticket claimed by " + actor.email(),
                now
        ));
        return buildDetail(ticket, actor);
    }

    @Transactional
    public ServiceDeskDtos.TicketDetailResponse assignTicket(UUID ticketId, UUID assigneeId, AuthenticatedUser actor) {
        if (actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Forbidden", "Only admins can assign tickets to other agents");
        }
        TicketEntity ticket = ticketRepository.findByIdForUpdate(ticketId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket Not Found", "Ticket not found: " + ticketId));
        UserEntity assignee = userRepository.findById(assigneeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assignee Not Found", "User not found: " + assigneeId));
        if (assignee.getRole() == Role.CUSTOMER) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid Assignee", "Tickets can only be assigned to AGENT or ADMIN users");
        }

        Instant now = clock.instant();
        ticket.assignTo(assignee.getId(), now);
        ticketRepository.save(ticket);

        auditLogRepository.save(new TicketAuditLogEntity(
                ticket.getId(), actor.id(), actor.email(), actor.role(),
                "ASSIGNED",
                "Assigned to " + assignee.getEmail(),
                now
        ));
        return buildDetail(ticket, actor);
    }

    @Transactional
    public ServiceDeskDtos.TicketDetailResponse updateStatus(UUID ticketId,
                                                             ServiceDeskDtos.UpdateStatusRequest request,
                                                             AuthenticatedUser actor) {
        TicketEntity ticket = ticketRepository.findByIdForUpdate(ticketId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket Not Found", "Ticket not found: " + ticketId));
        enforceAccess(ticket, actor);

        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ApiException(HttpStatus.CONFLICT, "Ticket Closed", "Closed tickets cannot be reopened or modified");
        }

        if (actor.role() == Role.CUSTOMER) {
            if (!(ticket.getStatus() == TicketStatus.RESOLVED && request.status() == TicketStatus.CLOSED)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Forbidden", "Customers can only close their own resolved tickets");
            }
        } else {
            validateStaffTransition(ticket.getStatus(), request.status());
        }

        TicketStatus previous = ticket.getStatus();
        Instant now = clock.instant();
        ticket.changeStatus(request.status(), now);
        ticketRepository.save(ticket);

        String details = "Status changed from " + previous + " to " + request.status();
        if (request.note() != null && !request.note().isBlank()) {
            details += " — " + request.note().trim();
        }
        auditLogRepository.save(new TicketAuditLogEntity(
                ticket.getId(), actor.id(), actor.email(), actor.role(),
                "STATUS_CHANGED",
                details,
                now
        ));
        return buildDetail(ticket, actor);
    }

    @Transactional
    public ServiceDeskDtos.TicketDetailResponse addComment(UUID ticketId,
                                                           ServiceDeskDtos.AddCommentRequest request,
                                                           AuthenticatedUser actor) {
        TicketEntity ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket Not Found", "Ticket not found: " + ticketId));
        enforceAccess(ticket, actor);

        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ApiException(HttpStatus.CONFLICT, "Ticket Closed", "Cannot add comments to a closed ticket");
        }

        boolean internal = request.internalNote();
        if (internal && actor.role() == Role.CUSTOMER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Forbidden", "Customers cannot create internal notes");
        }

        Instant now = clock.instant();
        commentRepository.save(new TicketCommentEntity(
                ticket.getId(), actor.id(), request.body().trim(), internal, now));
        auditLogRepository.save(new TicketAuditLogEntity(
                ticket.getId(), actor.id(), actor.email(), actor.role(),
                internal ? "INTERNAL_NOTE_ADDED" : "COMMENT_ADDED",
                internal ? "Internal note posted" : "Public reply posted",
                now
        ));
        return buildDetail(ticket, actor);
    }

    @Transactional(readOnly = true)
    public ServiceDeskDtos.DashboardSummaryResponse getDashboardSummary() {
        List<TicketEntity> all = ticketRepository.findAll();
        Instant now = clock.instant();

        long open = 0, inProgress = 0, waiting = 0, resolved = 0, closed = 0;
        long unassigned = 0, breached = 0, atRisk = 0, met = 0, completed = 0;
        Map<UUID, long[]> agentCounts = new HashMap<>();

        for (TicketEntity t : all) {
            switch (t.getStatus()) {
                case OPEN -> open++;
                case IN_PROGRESS -> inProgress++;
                case WAITING_CUSTOMER -> waiting++;
                case RESOLVED -> resolved++;
                case CLOSED -> closed++;
            }
            boolean active = t.getStatus() != TicketStatus.RESOLVED && t.getStatus() != TicketStatus.CLOSED;
            if (active && t.getAssigneeId() == null) {
                unassigned++;
            }
            SlaStatus sla = t.computeSlaStatus(now);
            if (sla == SlaStatus.BREACHED) {
                breached++;
            } else if (sla == SlaStatus.AT_RISK) {
                atRisk++;
            } else if (sla == SlaStatus.MET) {
                met++;
            }
            if (!active) {
                completed++;
            }
            if (active && t.getAssigneeId() != null) {
                long[] pair = agentCounts.computeIfAbsent(t.getAssigneeId(), k -> new long[2]);
                pair[0]++;
                if (sla == SlaStatus.BREACHED) {
                    pair[1]++;
                }
            }
        }

        double compliance = completed == 0 ? 100.0 : Math.round((met * 1000.0) / completed) / 10.0;
        Map<UUID, UserEntity> agents = userRepository.findAllById(agentCounts.keySet()).stream()
                .collect(Collectors.toMap(UserEntity::getId, u -> u));

        List<ServiceDeskDtos.AgentWorkload> workload = new ArrayList<>();
        for (Map.Entry<UUID, long[]> entry : agentCounts.entrySet()) {
            UserEntity u = agents.get(entry.getKey());
            String name = u != null ? u.getFullName() : entry.getKey().toString();
            workload.add(new ServiceDeskDtos.AgentWorkload(entry.getKey(), name, entry.getValue()[0], entry.getValue()[1]));
        }
        workload.sort(Comparator.comparingLong(ServiceDeskDtos.AgentWorkload::activeTickets).reversed());

        return new ServiceDeskDtos.DashboardSummaryResponse(
                all.size(), open, inProgress, waiting, resolved, closed,
                unassigned, breached, atRisk, compliance, workload
        );
    }

    private void enforceAccess(TicketEntity ticket, AuthenticatedUser actor) {
        if (actor.role() == Role.CUSTOMER && !ticket.getRequesterId().equals(actor.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Forbidden", "You can only access your own tickets");
        }
    }

    private ServiceDeskDtos.TicketDetailResponse buildDetail(TicketEntity ticket, AuthenticatedUser viewer) {
        List<TicketCommentEntity> rawComments = commentRepository.findByTicketIdOrderByCreatedAtAsc(ticket.getId());
        List<TicketCommentEntity> visibleComments = viewer.role() == Role.CUSTOMER
                ? rawComments.stream().filter(c -> !c.isInternalNote()).toList()
                : rawComments;
        List<TicketAuditLogEntity> auditLogs = auditLogRepository.findByTicketIdOrderByOccurredAtAsc(ticket.getId());

        Set<UUID> userIds = visibleComments.stream().map(TicketCommentEntity::getAuthorId).collect(Collectors.toSet());
        userIds.add(ticket.getRequesterId());
        if (ticket.getAssigneeId() != null) {
            userIds.add(ticket.getAssigneeId());
        }
        Map<UUID, UserEntity> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(UserEntity::getId, u -> u));

        Instant now = clock.instant();
        ServiceDeskDtos.TicketSummaryResponse summary = toSummary(ticket, users, now);

        List<ServiceDeskDtos.CommentResponse> commentResponses = visibleComments.stream().map(c -> {
            UserEntity author = users.get(c.getAuthorId());
            return new ServiceDeskDtos.CommentResponse(
                    c.getId(),
                    c.getAuthorId(),
                    author != null ? author.getFullName() : "Unknown",
                    author != null ? author.getRole() : Role.CUSTOMER,
                    c.getBody(),
                    c.isInternalNote(),
                    c.getCreatedAt()
            );
        }).toList();

        List<ServiceDeskDtos.AuditLogResponse> auditResponses = auditLogs.stream()
                .filter(a -> viewer.role() != Role.CUSTOMER || !"INTERNAL_NOTE_ADDED".equals(a.getAction()))
                .map(a -> toAuditResponse(a, viewer))
                .toList();

        return new ServiceDeskDtos.TicketDetailResponse(
                summary, ticket.getDescription(), ticket.getResolvedAt(), commentResponses, auditResponses);
    }

    private void validateStaffTransition(TicketStatus current, TicketStatus next) {
        if (current == next) {
            return;
        }
        boolean allowed = switch (current) {
            case OPEN -> next == TicketStatus.IN_PROGRESS || next == TicketStatus.WAITING_CUSTOMER
                    || next == TicketStatus.RESOLVED || next == TicketStatus.CLOSED;
            case IN_PROGRESS -> next == TicketStatus.WAITING_CUSTOMER || next == TicketStatus.RESOLVED
                    || next == TicketStatus.CLOSED;
            case WAITING_CUSTOMER -> next == TicketStatus.IN_PROGRESS || next == TicketStatus.RESOLVED
                    || next == TicketStatus.CLOSED;
            case RESOLVED -> next == TicketStatus.IN_PROGRESS || next == TicketStatus.CLOSED;
            case CLOSED -> false;
        };
        if (!allowed) {
            throw new ApiException(HttpStatus.CONFLICT, "Invalid Status Transition",
                    "Cannot transition ticket from " + current + " to " + next);
        }
    }

    private ServiceDeskDtos.AuditLogResponse toAuditResponse(TicketAuditLogEntity a, AuthenticatedUser viewer) {
        if (viewer.role() != Role.CUSTOMER) {
            return new ServiceDeskDtos.AuditLogResponse(
                    a.getId(), a.getActorEmail(), a.getActorRole(), a.getAction(), a.getDetails(), a.getOccurredAt());
        }
        boolean isStaffActor = !"CUSTOMER".equals(a.getActorRole());
        String safeActor = isStaffActor ? "Support Team" : a.getActorEmail();
        String safeDetails = switch (a.getAction()) {
            case "CLAIMED", "ASSIGNED" -> "Ticket assigned to Support Team";
            case "STATUS_CHANGED" -> {
                int sep = a.getDetails().indexOf(" — ");
                yield sep > 0 ? a.getDetails().substring(0, sep) : a.getDetails();
            }
            default -> a.getDetails();
        };
        return new ServiceDeskDtos.AuditLogResponse(
                a.getId(), safeActor, a.getActorRole(), a.getAction(), safeDetails, a.getOccurredAt());
    }

    private Map<UUID, UserEntity> loadUsersFor(List<TicketEntity> tickets) {
        Set<UUID> ids = tickets.stream()
                .flatMap(t -> t.getAssigneeId() != null
                        ? java.util.stream.Stream.of(t.getRequesterId(), t.getAssigneeId())
                        : java.util.stream.Stream.of(t.getRequesterId()))
                .collect(Collectors.toSet());
        return userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(UserEntity::getId, u -> u));
    }

    private ServiceDeskDtos.TicketSummaryResponse toSummary(TicketEntity t, Map<UUID, UserEntity> users, Instant now) {
        UserEntity req = users.get(t.getRequesterId());
        UserEntity ass = t.getAssigneeId() != null ? users.get(t.getAssigneeId()) : null;
        return new ServiceDeskDtos.TicketSummaryResponse(
                t.getId(),
                t.getCode(),
                t.getTitle(),
                t.getCategory(),
                t.getPriority(),
                t.getStatus(),
                t.computeSlaStatus(now),
                t.getSlaDueAt(),
                t.getRequesterId(),
                req != null ? req.getFullName() : "Unknown",
                t.getAssigneeId(),
                ass != null ? ass.getFullName() : null,
                t.getCreatedAt(),
                t.getUpdatedAt()
        );
    }
}
