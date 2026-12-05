package com.foodhub.payment.exception;

import org.springframework.http.HttpStatus;

public class PaymentProcessingException extends RuntimeException {

    private final HttpStatus status;

    public PaymentProcessingException(String message) {
        super(message);
        this.status = HttpStatus.BAD_REQUEST;
    }

    public PaymentProcessingException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public PaymentProcessingException(String message, Throwable cause) {
        super(message, cause);
        this.status = HttpStatus.BAD_GATEWAY;
    }

    public PaymentProcessingException(String message, HttpStatus status, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
