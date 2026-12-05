package com.foodhub.fulfilment.exception;

/**
 * No fulfilment type was given and none is known yet for the order
 * (its order.created event has not arrived). Mapped to 422.
 */
public class OrderDetailsUnavailableException extends RuntimeException {
    public OrderDetailsUnavailableException(String message) {
        super(message);
    }
}
