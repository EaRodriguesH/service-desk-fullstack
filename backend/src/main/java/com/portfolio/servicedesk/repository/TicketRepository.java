package com.portfolio.servicedesk.repository;

import com.portfolio.servicedesk.domain.TicketEntity;
import com.portfolio.servicedesk.domain.TicketPriority;
import com.portfolio.servicedesk.domain.TicketStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TicketRepository extends JpaRepository<TicketEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TicketEntity t WHERE t.id = :id")
    Optional<TicketEntity> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            SELECT t FROM TicketEntity t
            WHERE (:requesterId IS NULL OR t.requesterId = :requesterId)
              AND (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:unassignedOnly = FALSE OR t.assigneeId IS NULL)
            ORDER BY t.slaDueAt ASC, t.createdAt DESC
            """)
    Page<TicketEntity> search(@Param("requesterId") UUID requesterId,
                              @Param("status") TicketStatus status,
                              @Param("priority") TicketPriority priority,
                              @Param("unassignedOnly") boolean unassignedOnly,
                              Pageable pageable);

    @Query("""
            SELECT t FROM TicketEntity t
            WHERE t.status IN (com.portfolio.servicedesk.domain.TicketStatus.OPEN,
                               com.portfolio.servicedesk.domain.TicketStatus.IN_PROGRESS,
                               com.portfolio.servicedesk.domain.TicketStatus.WAITING_CUSTOMER)
              AND (:unassignedOnly = FALSE OR t.assigneeId IS NULL)
            ORDER BY t.slaDueAt ASC
            """)
    List<TicketEntity> findQueue(@Param("unassignedOnly") boolean unassignedOnly);
}
