package com.portfolio.servicedesk;

import com.portfolio.servicedesk.domain.SlaStatus;
import com.portfolio.servicedesk.domain.TicketEntity;
import com.portfolio.servicedesk.domain.TicketPriority;
import com.portfolio.servicedesk.domain.TicketStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TicketSlaUnitTest {

    @Test
    void computesOnTrackAtRiskBreachedAndMetCorrectly() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        TicketEntity urgent = new TicketEntity(
                UUID.randomUUID(), "SD-TEST0001", "Checkout outage", "500 errors",
                "INFRA", TicketPriority.URGENT, UUID.randomUUID(), t0);

        // URGENT = 2h SLA -> due at 12:00Z, at risk in last 30 min
        assertThat(urgent.getSlaDueAt()).isEqualTo(t0.plus(2, ChronoUnit.HOURS));
        assertThat(urgent.computeSlaStatus(t0.plus(30, ChronoUnit.MINUTES))).isEqualTo(SlaStatus.ON_TRACK);
        assertThat(urgent.computeSlaStatus(t0.plus(100, ChronoUnit.MINUTES))).isEqualTo(SlaStatus.AT_RISK);
        assertThat(urgent.computeSlaStatus(t0.plus(125, ChronoUnit.MINUTES))).isEqualTo(SlaStatus.BREACHED);

        // Resolved before deadline -> MET
        urgent.changeStatus(TicketStatus.RESOLVED, t0.plus(90, ChronoUnit.MINUTES));
        assertThat(urgent.computeSlaStatus(t0.plus(5, ChronoUnit.HOURS))).isEqualTo(SlaStatus.MET);
    }

    @Test
    void resolvedAfterDeadlineRemainsBreached() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        TicketEntity high = new TicketEntity(
                UUID.randomUUID(), "SD-TEST0002", "Slow query", "Reports timing out",
                "DB", TicketPriority.HIGH, UUID.randomUUID(), t0);

        high.changeStatus(TicketStatus.RESOLVED, t0.plus(9, ChronoUnit.HOURS));
        assertThat(high.computeSlaStatus(t0.plus(10, ChronoUnit.HOURS))).isEqualTo(SlaStatus.BREACHED);
    }
}
