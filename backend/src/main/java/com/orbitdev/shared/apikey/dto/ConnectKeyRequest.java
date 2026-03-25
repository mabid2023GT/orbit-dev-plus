package com.orbitdev.shared.apikey.dto;

import jakarta.validation.constraints.NotBlank;

public record ConnectKeyRequest(
        @NotBlank(message = "API key is required")
        String apiKey
) {
}
