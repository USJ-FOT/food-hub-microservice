package com.foodhub.fulfilment.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/**
 * The only parts of order-service's order.created event this service uses.
 * Every other field (customer name, email, phone, prices, items...) is ignored
 * and never stored. Treated as untrusted input and validated before use.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class OrderCreatedEventPayload {

    private UUID orderId;
    /** order-service spells it "fulfillmentType" (DELIVERY or COLLECTION). */
    private String fulfillmentType;
    private String deliveryAddress;

    public OrderCreatedEventPayload() {
    }

    public OrderCreatedEventPayload(UUID orderId, String fulfillmentType, String deliveryAddress) {
        this.orderId = orderId;
        this.fulfillmentType = fulfillmentType;
        this.deliveryAddress = deliveryAddress;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public String getFulfillmentType() {
        return fulfillmentType;
    }

    public void setFulfillmentType(String fulfillmentType) {
        this.fulfillmentType = fulfillmentType;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }
}
