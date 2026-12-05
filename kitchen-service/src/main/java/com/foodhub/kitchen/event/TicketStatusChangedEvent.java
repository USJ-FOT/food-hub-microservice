package com.foodhub.kitchen.event;

import com.foodhub.kitchen.enums.TicketStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/** Published inside the status-update transaction so Kafka emission happens only after commit. */
public record TicketStatusChangedEvent(
        UUID ticketId,
        UUID orderId,
        TicketStatus previousStatus,
        TicketStatus status,
        LocalDateTime occurredAt
) {
}
