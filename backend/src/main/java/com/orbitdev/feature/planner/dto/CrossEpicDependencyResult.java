package com.orbitdev.feature.planner.dto;

import java.util.List;

public record CrossEpicDependencyResult(
        List<DependencyEdgeDto> crossEpicDependencies
) {

    public record DependencyEdgeDto(
            String from,
            String to,
            String reason
    ) {}
}
