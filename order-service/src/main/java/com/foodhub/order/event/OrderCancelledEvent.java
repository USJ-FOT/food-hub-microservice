package com.foodhub.order.event;

import java.time.LocalDateTime;
import java.util.UUID;

public class OrderCancelledEvent {

    private String eventId;
    private String eventType = "ORDER_CANCELLED";
    private Integer eventVersion = 1;
    private UUID orderId;
    private String orderNumber;
    private String reason;
    private LocalDateTime occurredAt;

    public OrderCancelledEvent() {
    }

    public OrderCancelledEvent(UUID orderId, String orderNumber, String reason) {
        this.eventId = UUID.randomUUID().toString();
        this.eventType = "ORDER_CANCELLED";
        this.eventVersion = 1;
        this.orderId = orderId;
        this.orderNumber = orderNumber;
        this.reason = reason;
        this.occurredAt = LocalDateTime.now();
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public Integer getEventVersion() {
        return eventVersion;
    }

    public void setEventVersion(Integer eventVersion) {
        this.eventVersion = eventVersion;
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

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }
}
