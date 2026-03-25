package com.orbitdev.shared.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends OrbitDevException {

    public ConflictException(String message) {
        super("CONFLICT", HttpStatus.CONFLICT, message);
    }

    public ConflictException(String errorCode, String message) {
        super(errorCode, HttpStatus.CONFLICT, message);
    }
}
