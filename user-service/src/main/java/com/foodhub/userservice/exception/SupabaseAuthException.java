package com.foodhub.userservice.exception;

import org.springframework.http.HttpStatus;

public class SupabaseAuthException extends RuntimeException {
    private final HttpStatus status;

    public SupabaseAuthException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public SupabaseAuthException(String message, HttpStatus status, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
