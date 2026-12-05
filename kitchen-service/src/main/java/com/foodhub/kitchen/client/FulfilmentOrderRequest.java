package com.foodhub.kitchen.client;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Body sent to POST /api/fulfilment/orders when a kitchen ticket becomes READY.
 */
public class FulfilmentOrderRequest {

    private UUID orderId;
    private UUID kitchenTicketId;
    private LocalDateTime readyAt;

    public FulfilmentOrderRequest() {
    }

    public FulfilmentOrderRequest(UUID orderId, UUID kitchenTicketId, LocalDateTime readyAt) {
        this.orderId = orderId;
        this.kitchenTicketId = kitchenTicketId;
        this.readyAt = readyAt;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public UUID getKitchenTicketId() {
        return kitchenTicketId;
    }

    public void setKitchenTicketId(UUID kitchenTicketId) {
        this.kitchenTicketId = kitchenTicketId;
    }

    public LocalDateTime getReadyAt() {
        return readyAt;
    }

    public void setReadyAt(LocalDateTime readyAt) {
        this.readyAt = readyAt;
    }
}
