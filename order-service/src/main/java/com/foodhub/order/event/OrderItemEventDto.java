package com.foodhub.order.event;

import java.math.BigDecimal;
import java.util.UUID;

public class OrderItemEventDto {

    private UUID menuItemId;
    private String menuItemName;
    private BigDecimal unitPrice;
    private Integer quantity;
    private String specialInstructions;
    private BigDecimal lineTotal;

    public OrderItemEventDto() {
    }

    public OrderItemEventDto(UUID menuItemId, String menuItemName, BigDecimal unitPrice,
                             Integer quantity, String specialInstructions, BigDecimal lineTotal) {
        this.menuItemId = menuItemId;
        this.menuItemName = menuItemName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
        this.specialInstructions = specialInstructions;
        this.lineTotal = lineTotal;
    }

    public UUID getMenuItemId() {
        return menuItemId;
    }

    public void setMenuItemId(UUID menuItemId) {
        this.menuItemId = menuItemId;
    }

    public String getMenuItemName() {
        return menuItemName;
    }

    public void setMenuItemName(String menuItemName) {
        this.menuItemName = menuItemName;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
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

    public BigDecimal getLineTotal() {
        return lineTotal;
    }

    public void setLineTotal(BigDecimal lineTotal) {
        this.lineTotal = lineTotal;
    }
}
