package com.foodhub.fulfilment.enums;

/**
 * Fulfilment lifecycle.
 * COLLECTION: AWAITING_COLLECTION -> COLLECTED.
 * DELIVERY:   UNASSIGNED -> ASSIGNED -> OUT_FOR_DELIVERY -> DELIVERED.
 */
public enum FulfilmentStatus {
    AWAITING_COLLECTION,
    COLLECTED,
    UNASSIGNED,
    ASSIGNED,
    OUT_FOR_DELIVERY,
    DELIVERED
}
