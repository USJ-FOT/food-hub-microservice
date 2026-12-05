package com.foodhub.order.dto;

import com.foodhub.order.enums.OrderStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public class OrderStatusResponse {

    private UUID orderId;
    private String orderNumber;
    private OrderStatus orderStatus;
    private LocalDateTime updatedAt;
    private String message;

    public OrderStatusResponse() {
    }

    public OrderStatusResponse(UUID orderId, String orderNumber, OrderStatus orderStatus, LocalDateTime updatedAt, String message) {
        this.orderId = orderId;
        this.orderNumber = orderNumber;
        this.orderStatus = orderStatus;
        this.updatedAt = updatedAt;
        this.message = message;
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

    public OrderStatus getOrderStatus() {
        return orderStatus;
    }

    public void setOrderStatus(OrderStatus orderStatus) {
        this.orderStatus = orderStatus;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
