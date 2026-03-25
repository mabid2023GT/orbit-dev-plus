package com.orbitdev.shared.exception;

import org.springframework.http.HttpStatus;

public class ClaudeApiException extends OrbitDevException {

    public ClaudeApiException(String errorCode, HttpStatus httpStatus, String message) {
        super(errorCode, httpStatus, message);
    }

    public static ClaudeApiException apiError(String message) {
        return new ClaudeApiException("CLAUDE_API_ERROR", HttpStatus.BAD_GATEWAY, message);
    }

    public static ClaudeApiException rateLimited(String message) {
        return new ClaudeApiException("CLAUDE_RATE_LIMITED", HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    public static ClaudeApiException timeout(String message) {
        return new ClaudeApiException("CLAUDE_TIMEOUT", HttpStatus.GATEWAY_TIMEOUT, message);
    }

    public static ClaudeApiException invalidResponse(String message) {
        return new ClaudeApiException("CLAUDE_INVALID_RESPONSE", HttpStatus.BAD_GATEWAY, message);
    }

    public static ClaudeApiException authFailed(String message) {
        return new ClaudeApiException("CLAUDE_AUTH_FAILED", HttpStatus.UNAUTHORIZED, message);
    }

    public static ClaudeApiException billingInactive(String message) {
        return new ClaudeApiException("CLAUDE_BILLING_INACTIVE", HttpStatus.PAYMENT_REQUIRED, message);
    }

    public static ClaudeApiException disabled(String message) {
        return new ClaudeApiException("CLAUDE_DISABLED", HttpStatus.SERVICE_UNAVAILABLE, message);
    }
}
