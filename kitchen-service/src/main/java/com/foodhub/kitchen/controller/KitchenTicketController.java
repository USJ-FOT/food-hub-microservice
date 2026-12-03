package com.foodhub.kitchen.controller;

import com.foodhub.kitchen.dto.KitchenTicketRequest;
import com.foodhub.kitchen.dto.KitchenTicketResponse;
import com.foodhub.kitchen.dto.PagedResponse;
import com.foodhub.kitchen.dto.TicketStatusUpdateRequest;
import com.foodhub.kitchen.enums.TicketStatus;
import com.foodhub.kitchen.service.KitchenTicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/kitchen/tickets")
@Tag(name = "Kitchen Ticket Controller", description = "Kitchen tickets for confirmed orders and their preparation status")
public class KitchenTicketController {

    private static final String DEFAULT_PAGE_SIZE = "20";

    private final KitchenTicketService ticketService;

    public KitchenTicketController(KitchenTicketService ticketService) {
        this.ticketService = ticketService;
    }

    @PostMapping
    @Operation(summary = "Create kitchen ticket", description = "Creates a RECEIVED ticket for a confirmed order (one ticket per order)")
    public ResponseEntity<KitchenTicketResponse> createTicket(@Valid @RequestBody KitchenTicketRequest request) {
        KitchenTicketResponse response = ticketService.createTicket(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.getId())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    @Operation(summary = "List kitchen tickets", description = "Lists tickets oldest first, optionally filtered by status")
    public ResponseEntity<PagedResponse<KitchenTicketResponse>> listTickets(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be 0 or greater") int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE)
            @Min(value = 1, message = "size must be at least 1")
            @Max(value = KitchenTicketService.MAX_PAGE_SIZE, message = "size must not exceed 100") int size) {
        return ResponseEntity.ok(ticketService.listTickets(status, page, size));
    }

    @GetMapping("/scheduled")
    @Operation(summary = "List scheduled tickets", description = "Lists tickets with a scheduled time, earliest first")
    public ResponseEntity<PagedResponse<KitchenTicketResponse>> listScheduledTickets(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be 0 or greater") int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE)
            @Min(value = 1, message = "size must be at least 1")
            @Max(value = KitchenTicketService.MAX_PAGE_SIZE, message = "size must not exceed 100") int size) {
        return ResponseEntity.ok(ticketService.listScheduledTickets(status, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get kitchen ticket", description = "Gets a ticket with its items and current status")
    public ResponseEntity<KitchenTicketResponse> getTicket(@PathVariable UUID id) {
        return ResponseEntity.ok(ticketService.getTicket(id));
    }

    @GetMapping("/order/{orderId}")
    @Operation(summary = "Get ticket by order", description = "Gets the kitchen ticket (and latest status) for an order")
    public ResponseEntity<KitchenTicketResponse> getTicketByOrderId(@PathVariable UUID orderId) {
        return ResponseEntity.ok(ticketService.getTicketByOrderId(orderId));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update preparation status", description = "Only RECEIVED -> PREPARING -> READY is allowed; anything else returns 409")
    public ResponseEntity<KitchenTicketResponse> updateStatus(@PathVariable UUID id,
                                                              @Valid @RequestBody TicketStatusUpdateRequest request) {
        return ResponseEntity.ok(ticketService.updateStatus(id, request));
    }
}
