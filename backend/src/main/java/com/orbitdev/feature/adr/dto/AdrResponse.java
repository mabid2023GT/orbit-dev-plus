package com.orbitdev.feature.adr.dto;

import java.util.List;

public record AdrResponse(
        List<AdrDto> adrs,
        List<TicketUpdateDto> ticketUpdates,
        List<NewTicketDto> newTickets
) {

    public record AdrDto(
            String title,
            String context,
            List<AdrOptionDto> options,
            String recommendation,
            String reasoning
    ) {}

    public record AdrOptionDto(
            String name,
            List<String> pros,
            List<String> cons,
            boolean recommended
    ) {}

    public record TicketUpdateDto(
            String ticketDisplayId,
            String addToDescription
    ) {}

    public record NewTicketDto(
            String title,
            String description,
            String type,
            int storyPoints,
            String parentDisplayId
    ) {}
}
