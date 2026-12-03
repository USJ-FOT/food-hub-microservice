package com.foodhub.fulfilment.enums;

/**
 * Fulfilment lifecycle. Each status belongs to exactly one fulfilment type,
 * and transitions are strictly forward, one step at a time:
 * COLLECTION: AWAITING_COLLECTION -> COLLECTED.
 * DELIVERY:   UNASSIGNED -> ASSIGNED -> OUT_FOR_DELIVERY -> DELIVERED.
 */
public enum FulfilmentStatus {
    AWAITING_COLLECTION,
    COLLECTED,
    UNASSIGNED,
    ASSIGNED,
    OUT_FOR_DELIVERY,
    DELIVERED;

    /** Status a new fulfilment record starts in. */
    public static FulfilmentStatus initialFor(FulfilmentType type) {
        return type == FulfilmentType.DELIVERY ? UNASSIGNED : AWAITING_COLLECTION;
    }

    /** Returns true only when {@code target} is the single next step after this status. */
    public boolean canTransitionTo(FulfilmentStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case AWAITING_COLLECTION -> target == COLLECTED;
            case UNASSIGNED -> target == ASSIGNED;
            case ASSIGNED -> target == OUT_FOR_DELIVERY;
            case OUT_FOR_DELIVERY -> target == DELIVERED;
            case COLLECTED, DELIVERED -> false;
        };
    }

    public boolean isFinal() {
        return this == COLLECTED || this == DELIVERED;
    }
}
