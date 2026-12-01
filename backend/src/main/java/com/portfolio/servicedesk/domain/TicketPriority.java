package com.portfolio.servicedesk.domain;

import java.time.Duration;

public enum TicketPriority {
    URGENT(Duration.ofHours(2)),
    HIGH(Duration.ofHours(8)),
    MEDIUM(Duration.ofHours(24)),
    LOW(Duration.ofHours(72));

    private final Duration slaDuration;

    TicketPriority(Duration slaDuration) {
        this.slaDuration = slaDuration;
    }

    public Duration getSlaDuration() {
        return slaDuration;
    }
}
