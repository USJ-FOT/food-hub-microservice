package com.foodhub.fulfilment.dto;

import com.foodhub.fulfilment.enums.FulfilmentStatus;
import jakarta.validation.constraints.NotNull;

public class FulfilmentStatusUpdateRequest {

    @NotNull(message = "Status is required")
    private FulfilmentStatus status;

    public FulfilmentStatusUpdateRequest() {
    }

    public FulfilmentStatusUpdateRequest(FulfilmentStatus status) {
        this.status = status;
    }

    public FulfilmentStatus getStatus() {
        return status;
    }

    public void setStatus(FulfilmentStatus status) {
        this.status = status;
    }
}
