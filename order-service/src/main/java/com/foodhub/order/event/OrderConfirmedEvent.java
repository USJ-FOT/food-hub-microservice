package com.foodhub.order.event;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Published to {@code order.confirmed} when an order moves to CONFIRMED.
 * Consumed by kitchen-service to create the kitchen ticket.
 * Deliberately carries no customer personal data (name, email, phone, address):
 * the kitchen only needs what to cook and when.
 */
public class OrderConfirmedEvent {

    private String eventId;
    private String eventType = "ORDER_CONFIRMED";
    private Integer eventVersion = 1;
    private UUID orderId;
    private String orderNumber;
    private String fulfillmentType;
    private String specialInstructions;
    private Boolean scheduledOrder;
    private LocalDateTime scheduledFor;
    private List<OrderItemEventDto> items;
    private LocalDateTime occurredAt;

    public OrderConfirmedEvent() {
    }

    public OrderConfirmedEvent(UUID orderId, String orderNumber, String fulfillmentType,
                               String specialInstructions, Boolean scheduledOrder,
                               LocalDateTime scheduledFor, List<OrderItemEventDto> items) {
        this.eventId = UUID.randomUUID().toString();
        this.orderId = orderId;
        this.orderNumber = orderNumber;
        this.fulfillmentType = fulfillmentType;
        this.specialInstructions = specialInstructions;
        this.scheduledOrder = scheduledOrder;
        this.scheduledFor = scheduledFor;
        this.items = items;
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

    public String getFulfillmentType() {
        return fulfillmentType;
    }

    public void setFulfillmentType(String fulfillmentType) {
        this.fulfillmentType = fulfillmentType;
    }

    public String getSpecialInstructions() {
        return specialInstructions;
    }

    public void setSpecialInstructions(String specialInstructions) {
        this.specialInstructions = specialInstructions;
    }

    public Boolean getScheduledOrder() {
        return scheduledOrder;
    }

    public void setScheduledOrder(Boolean scheduledOrder) {
        this.scheduledOrder = scheduledOrder;
    }

    public LocalDateTime getScheduledFor() {
        return scheduledFor;
    }

    public void setScheduledFor(LocalDateTime scheduledFor) {
        this.scheduledFor = scheduledFor;
    }

    public List<OrderItemEventDto> getItems() {
        return items;
    }

    public void setItems(List<OrderItemEventDto> items) {
        this.items = items;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }
}
