package com.orbitdev.shared.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        int status,
        String error,
        String message,
        Object details,
        Instant timestamp,
        String path
) {

    public static ErrorResponse of(int status, String error, String message, String path) {
        return new ErrorResponse(status, error, message, null, Instant.now(), path);
    }

    public static ErrorResponse of(int status, String error, String message, Object details, String path) {
        return new ErrorResponse(status, error, message, details, Instant.now(), path);
    }
}
