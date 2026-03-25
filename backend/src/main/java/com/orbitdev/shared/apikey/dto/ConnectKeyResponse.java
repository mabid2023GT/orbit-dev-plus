package com.orbitdev.shared.apikey.dto;

import java.util.Map;

public record ConnectKeyResponse(
        ApiKeyResponse key,
        Map<String, Object> validationResult
) {
}
