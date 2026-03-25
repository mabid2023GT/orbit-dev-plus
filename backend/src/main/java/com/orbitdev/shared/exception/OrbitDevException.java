package com.orbitdev.shared.exception;

import org.springframework.http.HttpStatus;

public class OrbitDevException extends RuntimeException {

    private final String errorCode;
    private final HttpStatus httpStatus;

    public OrbitDevException(String errorCode, HttpStatus httpStatus, String message) {
        super(message);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
