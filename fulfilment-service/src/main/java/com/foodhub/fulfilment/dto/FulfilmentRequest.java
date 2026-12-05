package com.foodhub.fulfilment.dto;

import com.foodhub.fulfilment.enums.FulfilmentType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Creates a fulfilment record for a READY order.
 * The first three fields are exactly what kitchen-service sends
 * (orderId, kitchenTicketId, readyAt). type and deliveryAddress are optional:
 * when omitted they come from the order.created details this service keeps.
 * Status is intentionally not accepted: it is derived from the type.
 */
public class FulfilmentRequest {

    @NotNull(message = "Order ID is required")
    private UUID orderId;

    /** Sent by kitchen-service for traceability; not stored. */
    private UUID kitchenTicketId;

    /** Sent by kitchen-service; not stored. */
    private LocalDateTime readyAt;

    private FulfilmentType type;

    @Size(max = 255, message = "Delivery address must not exceed 255 characters")
    private String deliveryAddress;

    public FulfilmentRequest() {
    }

    public FulfilmentRequest(UUID orderId, FulfilmentType type, String deliveryAddress) {
        this.orderId = orderId;
        this.type = type;
        this.deliveryAddress = deliveryAddress;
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

    public FulfilmentType getType() {
        return type;
    }

    public void setType(FulfilmentType type) {
        this.type = type;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }
}
