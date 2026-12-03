package com.foodhub.fulfilment.exception;

/**
 * An assignment that conflicts with the current state: a COLLECTION order,
 * an order that is no longer UNASSIGNED, or a staff member who is not available.
 * Mapped to 409.
 */
public class AssignmentNotAllowedException extends RuntimeException {
    public AssignmentNotAllowedException(String message) {
        super(message);
    }
}
