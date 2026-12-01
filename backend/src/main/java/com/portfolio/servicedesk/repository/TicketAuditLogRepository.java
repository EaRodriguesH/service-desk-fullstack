package com.portfolio.servicedesk.repository;

import com.portfolio.servicedesk.domain.TicketAuditLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TicketAuditLogRepository extends JpaRepository<TicketAuditLogEntity, UUID> {
    List<TicketAuditLogEntity> findByTicketIdOrderByOccurredAtAsc(UUID ticketId);
}
