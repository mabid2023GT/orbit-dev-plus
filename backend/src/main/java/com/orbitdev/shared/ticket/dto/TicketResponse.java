package com.orbitdev.shared.ticket.dto;

import com.orbitdev.shared.ticket.model.Ticket;

import java.time.Instant;
import java.util.List;

public record TicketResponse(
        String displayId,
        String title,
        String description,
        String type,
        String status,
        Integer storyPoints,
        String parentDisplayId,
        List<String> dependsOn,
        List<String> blockedBy,
        Integer queuePosition,
        Instant createdAt,
        Instant updatedAt
) {

    public static TicketResponse from(Ticket ticket, List<String> dependsOn, List<String> blockedBy) {
        return new TicketResponse(
                ticket.getDisplayId(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getType().name(),
                ticket.getStatus().name(),
                ticket.getStoryPoints(),
                ticket.getParentDisplayId(),
                dependsOn,
                blockedBy,
                ticket.getQueuePosition(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt()
        );
    }
}
