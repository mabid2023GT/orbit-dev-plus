package com.orbitdev.shared.ticket.model;

import java.util.Map;
import java.util.Set;

public enum TicketStatus {
    PENDING,
    BLOCKED,
    READY,
    IN_PROGRESS,
    IN_REVIEW,
    DONE,
    CANCELED,
    FAILED;

    private static final Map<TicketStatus, Set<TicketStatus>> VALID_TRANSITIONS = Map.of(
            PENDING, Set.of(BLOCKED, READY, CANCELED),
            BLOCKED, Set.of(READY, CANCELED),
            READY, Set.of(IN_PROGRESS, CANCELED),
            IN_PROGRESS, Set.of(IN_REVIEW, FAILED, READY, CANCELED),
            IN_REVIEW, Set.of(DONE, CANCELED),
            FAILED, Set.of(IN_PROGRESS, CANCELED)
    );

    public boolean canTransitionTo(TicketStatus target) {
        Set<TicketStatus> allowed = VALID_TRANSITIONS.get(this);
        return allowed != null && allowed.contains(target);
    }
}
