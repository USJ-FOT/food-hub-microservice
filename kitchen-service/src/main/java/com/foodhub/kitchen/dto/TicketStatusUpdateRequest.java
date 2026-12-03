package com.foodhub.kitchen.dto;

import com.foodhub.kitchen.enums.TicketStatus;
import jakarta.validation.constraints.NotNull;

public class TicketStatusUpdateRequest {

    @NotNull(message = "Ticket status is required")
    private TicketStatus status;

    public TicketStatusUpdateRequest() {
    }

    public TicketStatusUpdateRequest(TicketStatus status) {
        this.status = status;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public void setStatus(TicketStatus status) {
        this.status = status;
    }
}
