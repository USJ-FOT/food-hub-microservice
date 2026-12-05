package com.foodhub.kitchen.enums;

/**
 * Preparation lifecycle of a kitchen ticket.
 * Allowed transitions are strictly forward: RECEIVED -> PREPARING -> READY.
 */
public enum TicketStatus {
    RECEIVED,
    PREPARING,
    READY,
    CANCELLED;

    /**
     * Returns true only when {@code target} is the single next step after this status.
     */
    public boolean canTransitionTo(TicketStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case RECEIVED -> target == PREPARING;
            case PREPARING -> target == READY;
            case READY, CANCELLED -> false;
        };
    }
}
