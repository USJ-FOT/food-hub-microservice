package com.foodhub.order.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public class FulfilmentStatusEventPayload {

    private UUID eventId;
    private UUID fulfilmentId;
    private UUID orderId;
    private String fulfilmentType;
    private String previousStatus;
    private String status;
    private LocalDateTime occurredAt;

    public FulfilmentStatusEventPayload() {
    }

    public FulfilmentStatusEventPayload(UUID eventId,
                                        UUID fulfilmentId,
                                        UUID orderId,
                                        String fulfilmentType,
                                        String previousStatus,
                                        String status,
                                        LocalDateTime occurredAt) {
        this.eventId = eventId;
        this.fulfilmentId = fulfilmentId;
        this.orderId = orderId;
        this.fulfilmentType = fulfilmentType;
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

    public UUID getFulfilmentId() {
        return fulfilmentId;
    }

    public void setFulfilmentId(UUID fulfilmentId) {
        this.fulfilmentId = fulfilmentId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public String getFulfilmentType() {
        return fulfilmentType;
    }

    public void setFulfilmentType(String fulfilmentType) {
        this.fulfilmentType = fulfilmentType;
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
