package com.foodhub.kitchen.service;

import com.foodhub.kitchen.dto.KitchenTicketRequest;
import com.foodhub.kitchen.dto.KitchenTicketResponse;
import com.foodhub.kitchen.dto.PagedResponse;
import com.foodhub.kitchen.dto.TicketStatusUpdateRequest;
import com.foodhub.kitchen.enums.TicketStatus;

import java.util.UUID;

public interface KitchenTicketService {

    int MAX_PAGE_SIZE = 100;

    KitchenTicketResponse createTicket(KitchenTicketRequest request);

    KitchenTicketResponse getTicket(UUID ticketId);

    KitchenTicketResponse getTicketByOrderId(UUID orderId);

    /** Lists tickets (oldest first), optionally filtered by status. */
    PagedResponse<KitchenTicketResponse> listTickets(TicketStatus status, int page, int size);

    /** Lists tickets that have a scheduled time, earliest scheduled first. */
    PagedResponse<KitchenTicketResponse> listScheduledTickets(TicketStatus status, int page, int size);

    KitchenTicketResponse updateStatus(UUID ticketId, TicketStatusUpdateRequest request);

    /** Cancels a RECEIVED ticket when order-service cancels the underlying order. */
    void cancelTicketByOrderId(UUID orderId);
}
