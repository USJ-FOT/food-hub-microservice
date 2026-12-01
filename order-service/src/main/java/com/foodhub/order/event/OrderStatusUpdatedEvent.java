package com.foodhub.order.event;

import java.time.LocalDateTime;
import java.util.UUID;

public class OrderStatusUpdatedEvent {

    private UUID orderId;
    private String orderNumber;
    private String previousStatus;
    private String newStatus;
    private LocalDateTime updatedAt;

    public OrderStatusUpdatedEvent() {
    }

    public OrderStatusUpdatedEvent(UUID orderId, String orderNumber, String previousStatus,
                                   String newStatus, LocalDateTime updatedAt) {
        this.orderId = orderId;
        this.orderNumber = orderNumber;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.updatedAt = updatedAt;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public void setOrderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
    }

    public String getPreviousStatus() {
        return previousStatus;
    }

    public void setPreviousStatus(String previousStatus) {
        this.previousStatus = previousStatus;
    }

    public String getNewStatus() {
        return newStatus;
    }

    public void setNewStatus(String newStatus) {
        this.newStatus = newStatus;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
