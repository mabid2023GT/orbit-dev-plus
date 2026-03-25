package com.orbitdev.shared.project.dto;

import com.orbitdev.shared.project.model.Project;

import java.time.Instant;
import java.util.UUID;

public record ProjectResponse(
        UUID id,
        String name,
        String description,
        String phase,
        Instant createdAt,
        Instant updatedAt
) {

    public static ProjectResponse from(Project project) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getPhase().name(),
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }
}
