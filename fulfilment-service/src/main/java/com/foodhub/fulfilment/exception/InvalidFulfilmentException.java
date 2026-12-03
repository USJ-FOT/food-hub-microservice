package com.foodhub.fulfilment.exception;

/** The request is well-formed JSON but breaks a business rule, e.g. a delivery without an address (mapped to 400). */
public class InvalidFulfilmentException extends RuntimeException {
    public InvalidFulfilmentException(String message) {
        super(message);
    }
}
