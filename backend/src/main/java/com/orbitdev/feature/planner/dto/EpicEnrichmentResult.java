package com.orbitdev.feature.planner.dto;

import java.util.List;

public record EpicEnrichmentResult(
        List<EnrichedTicketDto> enrichedTickets,
        List<DependencyEdgeDto> withinEpicDependencies,
        List<SuggestedTicketDto> suggestedNewTickets
) {

    public record DependencyEdgeDto(
            String from,
            String to,
            String reason
    ) {}

    public record SuggestedTicketDto(
            String title,
            String description,
            String type,
            int storyPoints,
            String parentDisplayId
    ) {}
}
