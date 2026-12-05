package com.foodhub.kitchen.event;

import java.time.LocalDateTime;
import java.util.UUID;

/** Published inside the status-update transaction when a ticket reaches READY. */
public record TicketReadyEvent(UUID ticketId, UUID orderId, LocalDateTime readyAt) {
}
