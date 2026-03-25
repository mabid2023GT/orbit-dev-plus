package com.orbitdev.shared.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class ValidationException extends OrbitDevException {

    private final Map<String, String> fieldErrors;

    public ValidationException(String message) {
        super("VALIDATION_ERROR", HttpStatus.UNPROCESSABLE_ENTITY, message);
        this.fieldErrors = null;
    }

    public ValidationException(String errorCode, String message) {
        super(errorCode, HttpStatus.UNPROCESSABLE_ENTITY, message);
        this.fieldErrors = null;
    }

    public ValidationException(String message, Map<String, String> fieldErrors) {
        super("VALIDATION_ERROR", HttpStatus.UNPROCESSABLE_ENTITY, message);
        this.fieldErrors = fieldErrors;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
