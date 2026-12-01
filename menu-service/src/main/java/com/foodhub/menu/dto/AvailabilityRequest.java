package com.foodhub.menu.dto;

import jakarta.validation.constraints.NotNull;

public class AvailabilityRequest {

    @NotNull(message = "Availability status must be specified (true or false)")
    private Boolean available;

    public AvailabilityRequest() {
    }

    public AvailabilityRequest(Boolean available) {
        this.available = available;
    }

    public Boolean getAvailable() {
        return available;
    }

    public void setAvailable(Boolean available) {
        this.available = available;
    }
}
