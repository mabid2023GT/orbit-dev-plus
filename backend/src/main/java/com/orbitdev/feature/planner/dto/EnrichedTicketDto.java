package com.orbitdev.feature.planner.dto;

import java.util.List;

public record EnrichedTicketDto(
        String displayId,
        String updatedDescription,
        String architectureNotes,
        List<String> dependsOnWithinEpic
) {}
