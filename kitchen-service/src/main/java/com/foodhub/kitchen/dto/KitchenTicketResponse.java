package com.foodhub.kitchen.dto;

import com.foodhub.kitchen.enums.TicketStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class KitchenTicketResponse {

    private UUID id;
    private UUID orderId;
    private TicketStatus status;
    private LocalDateTime scheduledTime;
    private String specialInstructions;
    private List<KitchenTicketItemResponse> items;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public KitchenTicketResponse() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public void setStatus(TicketStatus status) {
        this.status = status;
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

    public List<KitchenTicketItemResponse> getItems() {
        return items;
    }

    public void setItems(List<KitchenTicketItemResponse> items) {
        this.items = items;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
