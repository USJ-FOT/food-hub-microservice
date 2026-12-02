package com.foodhub.kitchen.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Payload for creating a kitchen ticket for a confirmed order.
 * Status is intentionally not accepted here: every new ticket starts as RECEIVED.
 */
public class KitchenTicketRequest {

    @NotNull(message = "Order ID is required")
    private UUID orderId;

    /** Null for ASAP orders; set for scheduled orders. */
    private LocalDateTime scheduledTime;

    @Size(max = 500, message = "Special instructions must not exceed 500 characters")
    private String specialInstructions;

    @NotEmpty(message = "Ticket must contain at least one item")
    @Size(max = 100, message = "Ticket must not contain more than 100 items")
    private List<@Valid @NotNull(message = "Item must not be null") KitchenTicketItemRequest> items;

    public KitchenTicketRequest() {
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public LocalDateTime getScheduledTime() {
        return scheduledTime;
    }

    public void setScheduledTime(LocalDateTime scheduledTime) {
        this.scheduledTime = scheduledTime;
    }

    public String getSpecialInstructions() {
        return specialInstructions;
    }

    public void setSpecialInstructions(String specialInstructions) {
        this.specialInstructions = specialInstructions;
    }

    public List<KitchenTicketItemRequest> getItems() {
        return items;
    }

    public void setItems(List<KitchenTicketItemRequest> items) {
        this.items = items;
    }
}
