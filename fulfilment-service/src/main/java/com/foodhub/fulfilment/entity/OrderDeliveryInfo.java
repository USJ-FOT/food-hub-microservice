package com.foodhub.fulfilment.entity;

import com.foodhub.fulfilment.enums.FulfilmentType;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Local projection of the fulfilment details from order-service's order.created
 * event (filled in Stage 2). Lets the kitchen's READY call, which carries only
 * the orderId, create the right kind of fulfilment record without calling
 * order-service or reading its database. Stores only what delivery needs.
 */
@Entity
@Table(name = "order_delivery_info")
public class OrderDeliveryInfo {

    /** order-service's order id (not generated here). */
    @Id
    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "fulfilment_type", nullable = false, length = 20)
    private FulfilmentType fulfilmentType;

    @Column(name = "delivery_address", length = 255)
    private String deliveryAddress;

    @Column(name = "received_at", nullable = false)
    private LocalDateTime receivedAt;

    public OrderDeliveryInfo() {
    }

    public OrderDeliveryInfo(UUID orderId, FulfilmentType fulfilmentType, String deliveryAddress) {
        this.orderId = orderId;
        this.fulfilmentType = fulfilmentType;
        this.deliveryAddress = deliveryAddress;
    }

    @PrePersist
    @PreUpdate
    protected void touch() {
        this.receivedAt = LocalDateTime.now();
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public FulfilmentType getFulfilmentType() {
        return fulfilmentType;
    }

    public void setFulfilmentType(FulfilmentType fulfilmentType) {
        this.fulfilmentType = fulfilmentType;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public LocalDateTime getReceivedAt() {
        return receivedAt;
    }

    public void setReceivedAt(LocalDateTime receivedAt) {
        this.receivedAt = receivedAt;
    }
}
