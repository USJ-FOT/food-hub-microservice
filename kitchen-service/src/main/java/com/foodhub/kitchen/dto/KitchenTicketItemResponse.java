package com.foodhub.kitchen.dto;

import java.util.UUID;

public class KitchenTicketItemResponse {

    private UUID id;
    private String itemName;
    private Integer quantity;
    private String customization;

    public KitchenTicketItemResponse() {
    }

    public KitchenTicketItemResponse(UUID id, String itemName, Integer quantity, String customization) {
        this.id = id;
        this.itemName = itemName;
        this.quantity = quantity;
        this.customization = customization;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getItemName() {
        return itemName;
    }

    public void setItemName(String itemName) {
        this.itemName = itemName;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public String getCustomization() {
        return customization;
    }

    public void setCustomization(String customization) {
        this.customization = customization;
    }
}
