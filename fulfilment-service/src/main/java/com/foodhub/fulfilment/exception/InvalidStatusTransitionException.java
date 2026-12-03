package com.foodhub.fulfilment.exception;

import com.foodhub.fulfilment.enums.FulfilmentStatus;

/** A status change that the fulfilment workflow does not allow (mapped to 409). */
public class InvalidStatusTransitionException extends RuntimeException {

    private final FulfilmentStatus currentStatus;
    private final FulfilmentStatus requestedStatus;

    public InvalidStatusTransitionException(FulfilmentStatus currentStatus, FulfilmentStatus requestedStatus) {
        this(currentStatus, requestedStatus, "Invalid status transition from " + currentStatus + " to " + requestedStatus
                + ". Allowed flows: AWAITING_COLLECTION -> COLLECTED; UNASSIGNED -> ASSIGNED -> OUT_FOR_DELIVERY -> DELIVERED");
    }

    public InvalidStatusTransitionException(FulfilmentStatus currentStatus, FulfilmentStatus requestedStatus,
                                            String message) {
        super(message);
        this.currentStatus = currentStatus;
        this.requestedStatus = requestedStatus;
    }

    public FulfilmentStatus getCurrentStatus() {
        return currentStatus;
    }

    public FulfilmentStatus getRequestedStatus() {
        return requestedStatus;
    }
}
