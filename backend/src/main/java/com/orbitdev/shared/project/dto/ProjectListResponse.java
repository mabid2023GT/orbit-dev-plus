package com.orbitdev.shared.project.dto;

import com.orbitdev.shared.project.model.Project;

import java.time.Instant;
import java.util.UUID;

public record ProjectListResponse(
        UUID id,
        String name,
        String phase,
        long ticketCount,
        Instant createdAt,
        Instant updatedAt
) {

    public static ProjectListResponse from(Project project, long ticketCount) {
        return new ProjectListResponse(
                project.getId(),
                project.getName(),
                project.getPhase().name(),
                ticketCount,
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }
}
