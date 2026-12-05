package com.foodhub.kitchen.event;

import java.time.LocalDateTime;
import java.util.UUID;

public class KitchenTicketStatusEvent {

    private UUID eventId;
    private UUID ticketId;
    private UUID orderId;
    private String previousStatus;
    private String status;
    private LocalDateTime occurredAt;

    public KitchenTicketStatusEvent() {
    }

    public KitchenTicketStatusEvent(UUID eventId,
                                    UUID ticketId,
                                    UUID orderId,
                                    String previousStatus,
                                    String status,
                                    LocalDateTime occurredAt) {
        this.eventId = eventId;
        this.ticketId = ticketId;
        this.orderId = orderId;
        this.previousStatus = previousStatus;
        this.status = status;
        this.occurredAt = occurredAt;
    }

    public UUID getEventId() {
        return eventId;
    }

    public void setEventId(UUID eventId) {
        this.eventId = eventId;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public void setTicketId(UUID ticketId) {
        this.ticketId = ticketId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public String getPreviousStatus() {
        return previousStatus;
    }

    public void setPreviousStatus(String previousStatus) {
        this.previousStatus = previousStatus;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }
}
