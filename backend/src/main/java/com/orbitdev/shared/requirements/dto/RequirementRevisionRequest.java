package com.orbitdev.shared.requirements.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RequirementRevisionRequest(
        @NotBlank(message = "Feedback is required")
        @Size(min = 10, message = "Feedback must be at least 10 characters")
        String feedback
) {}
