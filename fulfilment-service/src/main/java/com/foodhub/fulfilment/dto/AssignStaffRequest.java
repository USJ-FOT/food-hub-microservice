package com.foodhub.fulfilment.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public class AssignStaffRequest {

    @NotNull(message = "Staff ID is required")
    private UUID staffId;

    public AssignStaffRequest() {
    }

    public AssignStaffRequest(UUID staffId) {
        this.staffId = staffId;
    }

    public UUID getStaffId() {
        return staffId;
    }

    public void setStaffId(UUID staffId) {
        this.staffId = staffId;
    }
}
