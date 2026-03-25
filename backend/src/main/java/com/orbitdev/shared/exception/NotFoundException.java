package com.orbitdev.shared.exception;

import org.springframework.http.HttpStatus;

public class NotFoundException extends OrbitDevException {

    public NotFoundException(String message) {
        super("NOT_FOUND", HttpStatus.NOT_FOUND, message);
    }

    public NotFoundException(String errorCode, String message) {
        super(errorCode, HttpStatus.NOT_FOUND, message);
    }
}
