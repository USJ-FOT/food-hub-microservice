package com.foodhub.kitchen.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The parts of order-service's {@code order.confirmed} event the kitchen needs.
 * Unknown fields are ignored so order-service can add fields without breaking us.
 * Treated as untrusted input: it is validated before a ticket is created.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class OrderConfirmedEventPayload {

    private UUID orderId;
    private String orderNumber;
    private String specialInstructions;
    private Boolean scheduledOrder;
    private LocalDateTime scheduledFor;
    private List<Item> items;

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

    public List<Item> getItems() {
        return items;
    }

    public void setItems(List<Item> items) {
        this.items = items;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Item {

        private String menuItemName;
        private Integer quantity;
        private String specialInstructions;

        public Item() {
        }

        public Item(String menuItemName, Integer quantity, String specialInstructions) {
            this.menuItemName = menuItemName;
            this.quantity = quantity;
            this.specialInstructions = specialInstructions;
        }

        public String getMenuItemName() {
            return menuItemName;
        }

        public void setMenuItemName(String menuItemName) {
            this.menuItemName = menuItemName;
        }

        public Integer getQuantity() {
            return quantity;
        }

        public void setQuantity(Integer quantity) {
            this.quantity = quantity;
        }

        public String getSpecialInstructions() {
            return specialInstructions;
        }

        public void setSpecialInstructions(String specialInstructions) {
            this.specialInstructions = specialInstructions;
        }
    }
}
