package com.foodhub.fulfilment.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public class DeliveryStaffResponse {

    private UUID id;
    private String name;
    private String phone;
    private boolean available;
    private LocalDateTime createdAt;

    public DeliveryStaffResponse() {
    }

    public DeliveryStaffResponse(UUID id, String name, String phone, boolean available, LocalDateTime createdAt) {
        this.id = id;
        this.name = name;
        this.phone = phone;
        this.available = available;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
