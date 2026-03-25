package com.orbitdev.feature.sprint.dto;

import java.util.List;

public record SprintPlanResponse(
        String projectId,
        String reviewSessionId,
        List<EpicDto> epics,
        List<String> risks,
        int totalStoryPoints,
        int totalTickets,
        double totalHumanDevHours,
        double totalVibeCodingHours
) {

    public record EpicDto(
            String displayId,
            String title,
            String description,
            int storyPoints,
            double humanDevHours,
            double vibeCodingHours,
            List<StoryDto> stories
    ) {}

    public record StoryDto(
            String displayId,
            String title,
            String description,
            int storyPoints,
            double humanDevHours,
            double vibeCodingHours,
            List<TaskDto> tasks
    ) {}

    public record TaskDto(
            String displayId,
            String title,
            String description,
            int storyPoints,
            double humanDevHours,
            double vibeCodingHours
    ) {}
}
