package com.foodhub.kitchen.mapper;

import com.foodhub.kitchen.dto.KitchenTicketItemRequest;
import com.foodhub.kitchen.dto.KitchenTicketItemResponse;
import com.foodhub.kitchen.dto.KitchenTicketRequest;
import com.foodhub.kitchen.dto.KitchenTicketResponse;
import com.foodhub.kitchen.entity.KitchenTicket;
import com.foodhub.kitchen.entity.KitchenTicketItem;
import com.foodhub.kitchen.enums.TicketStatus;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;

@Component
public class KitchenTicketMapper {

    /**
     * Builds a new ticket from an explicit allowlist of request fields.
     * Status, id and timestamps are always set server-side (no mass assignment).
     */
    public KitchenTicket toEntity(KitchenTicketRequest request) {
        KitchenTicket ticket = new KitchenTicket();
        ticket.setOrderId(request.getOrderId());
        ticket.setStatus(TicketStatus.RECEIVED);
        ticket.setScheduledTime(request.getScheduledTime());
        ticket.setSpecialInstructions(normalizeOptional(request.getSpecialInstructions()));
        for (KitchenTicketItemRequest itemRequest : request.getItems()) {
            ticket.addItem(new KitchenTicketItem(
                    normalize(itemRequest.getItemName()),
                    itemRequest.getQuantity(),
                    normalizeOptional(itemRequest.getCustomization())
            ));
        }
        return ticket;
    }

    public KitchenTicketResponse toResponse(KitchenTicket ticket) {
        if (ticket == null) {
            return null;
        }
        KitchenTicketResponse response = new KitchenTicketResponse();
        response.setId(ticket.getId());
        response.setOrderId(ticket.getOrderId());
        response.setStatus(ticket.getStatus());
        response.setScheduledTime(ticket.getScheduledTime());
        response.setSpecialInstructions(ticket.getSpecialInstructions());
        response.setItems(toItemResponses(ticket.getItems()));
        response.setCreatedAt(ticket.getCreatedAt());
        response.setUpdatedAt(ticket.getUpdatedAt());
        return response;
    }

    private List<KitchenTicketItemResponse> toItemResponses(List<KitchenTicketItem> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .map(item -> new KitchenTicketItemResponse(
                        item.getId(),
                        item.getItemName(),
                        item.getQuantity(),
                        item.getCustomization()))
                .toList();
    }

    private String normalize(String value) {
        return value == null ? null : Normalizer.normalize(value, Normalizer.Form.NFC).trim();
    }

    /** Trims and normalizes; blank optional text is stored as null. */
    private String normalizeOptional(String value) {
        String normalized = normalize(value);
        return (normalized == null || normalized.isEmpty()) ? null : normalized;
    }
}
