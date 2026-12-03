package com.foodhub.fulfilment.controller;

import com.foodhub.fulfilment.dto.AssignStaffRequest;
import com.foodhub.fulfilment.dto.FulfilmentRequest;
import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.dto.FulfilmentStatusUpdateRequest;
import com.foodhub.fulfilment.dto.PagedResponse;
import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;
import com.foodhub.fulfilment.service.FulfilmentService;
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

/**
 * Note the two kinds of id: GET .../orders/{orderId} takes order-service's order id
 * (what customers and kitchen know); assign and status take the fulfilment record id.
 */
@RestController
@RequestMapping("/api/fulfilment/orders")
@Tag(name = "Fulfilment Controller", description = "Collection and delivery of READY orders")
public class FulfilmentController {

    private static final String DEFAULT_PAGE_SIZE = "20";

    private final FulfilmentService fulfilmentService;

    public FulfilmentController(FulfilmentService fulfilmentService) {
        this.fulfilmentService = fulfilmentService;
    }

    @PostMapping
    @Operation(summary = "Create fulfilment record",
            description = "Called by kitchen-service when an order is READY. type/deliveryAddress are optional "
                    + "when the order's details are known from order.created")
    public ResponseEntity<FulfilmentResponse> createFulfilment(@Valid @RequestBody FulfilmentRequest request) {
        FulfilmentResponse response = fulfilmentService.createFulfilment(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{orderId}")
                .buildAndExpand(response.getOrderId())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Get fulfilment status by order", description = "Latest fulfilment status for an order ID")
    public ResponseEntity<FulfilmentResponse> getByOrderId(@PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfilmentService.getByOrderId(orderId));
    }

    @GetMapping
    @Operation(summary = "List fulfilments", description = "Oldest first, optionally filtered by status and/or type")
    public ResponseEntity<PagedResponse<FulfilmentResponse>> listFulfilments(
            @RequestParam(required = false) FulfilmentStatus status,
            @RequestParam(required = false) FulfilmentType type,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be 0 or greater") int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE)
            @Min(value = 1, message = "size must be at least 1")
            @Max(value = FulfilmentService.MAX_PAGE_SIZE, message = "size must not exceed 100") int size) {
        return ResponseEntity.ok(fulfilmentService.listFulfilments(status, type, page, size));
    }

    @PatchMapping("/{id}/assign")
    @Operation(summary = "Assign delivery staff",
            description = "Assigns an available staff member to an UNASSIGNED delivery (fulfilment id)")
    public ResponseEntity<FulfilmentResponse> assignStaff(@PathVariable UUID id,
                                                          @Valid @RequestBody AssignStaffRequest request) {
        return ResponseEntity.ok(fulfilmentService.assignStaff(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update fulfilment status",
            description = "AWAITING_COLLECTION -> COLLECTED; ASSIGNED -> OUT_FOR_DELIVERY -> DELIVERED. Invalid -> 409")
    public ResponseEntity<FulfilmentResponse> updateStatus(@PathVariable UUID id,
                                                           @Valid @RequestBody FulfilmentStatusUpdateRequest request) {
        return ResponseEntity.ok(fulfilmentService.updateStatus(id, request));
    }
}
