package com.portfolio.servicedesk.web;

import com.portfolio.servicedesk.domain.TicketPriority;
import com.portfolio.servicedesk.domain.TicketStatus;
import com.portfolio.servicedesk.security.AuthenticatedUser;
import com.portfolio.servicedesk.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @PostMapping("/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceDeskDtos.TicketDetailResponse createTicket(
            @Valid @RequestBody ServiceDeskDtos.CreateTicketRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor) {
        return ticketService.createTicket(request, actor);
    }

    @GetMapping("/tickets")
    public Page<ServiceDeskDtos.TicketSummaryResponse> listTickets(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(defaultValue = "false") boolean unassignedOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ticketService.listTickets(actor, status, priority, unassignedOnly, page, size);
    }

    @GetMapping("/tickets/queue")
    public List<ServiceDeskDtos.TicketSummaryResponse> listQueue(
            @RequestParam(defaultValue = "true") boolean unassignedOnly) {
        return ticketService.listQueue(unassignedOnly);
    }

    @GetMapping("/tickets/{id}")
    public ServiceDeskDtos.TicketDetailResponse getTicket(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser actor) {
        return ticketService.getTicket(id, actor);
    }

    @PostMapping("/tickets/{id}/claim")
    public ServiceDeskDtos.TicketDetailResponse claimTicket(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser actor) {
        return ticketService.claimTicket(id, actor);
    }

    @PatchMapping("/tickets/{id}/assign")
    public ServiceDeskDtos.TicketDetailResponse assignTicket(
            @PathVariable UUID id,
            @Valid @RequestBody ServiceDeskDtos.AssignTicketRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor) {
        return ticketService.assignTicket(id, request.assigneeId(), actor);
    }

    @PatchMapping("/tickets/{id}/status")
    public ServiceDeskDtos.TicketDetailResponse updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody ServiceDeskDtos.UpdateStatusRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor) {
        return ticketService.updateStatus(id, request, actor);
    }

    @PostMapping("/tickets/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceDeskDtos.TicketDetailResponse addComment(
            @PathVariable UUID id,
            @Valid @RequestBody ServiceDeskDtos.AddCommentRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor) {
        return ticketService.addComment(id, request, actor);
    }

    @GetMapping("/dashboard/summary")
    public ServiceDeskDtos.DashboardSummaryResponse dashboardSummary() {
        return ticketService.getDashboardSummary();
    }
}
