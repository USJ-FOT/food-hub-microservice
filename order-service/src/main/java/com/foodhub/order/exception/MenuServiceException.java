package com.foodhub.order.exception;

public class MenuServiceException extends RuntimeException {

    private final int statusCode;

    public MenuServiceException(String message) {
        super(message);
        this.statusCode = 503;
    }

    public MenuServiceException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
