package com.foodhub.fulfilment.event;

import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;

import java.time.LocalDateTime;
import java.util.UUID;

/** Spring domain event published when a fulfilment record changes status. */
public record FulfilmentStatusChangedEvent(
        UUID fulfilmentId,
        UUID orderId,
        FulfilmentType fulfilmentType,
        FulfilmentStatus previousStatus,
        FulfilmentStatus status,
        LocalDateTime occurredAt) {
}
