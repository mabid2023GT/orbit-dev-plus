package com.orbitdev.shared.apikey.dto;

import com.orbitdev.shared.apikey.model.ApiKey;

import java.time.Instant;

public record ApiKeyResponse(
        Long id,
        String provider,
        String keyHint,
        String status,
        Instant connectedAt,
        Instant firstUsedAt,
        Instant disconnectedAt
) {

    public static ApiKeyResponse from(ApiKey apiKey) {
        return new ApiKeyResponse(
                apiKey.getId(),
                apiKey.getProvider(),
                apiKey.getKeyHint(),
                apiKey.getStatus().name(),
                apiKey.getConnectedAt(),
                apiKey.getFirstUsedAt(),
                apiKey.getDisconnectedAt()
        );
    }
}
