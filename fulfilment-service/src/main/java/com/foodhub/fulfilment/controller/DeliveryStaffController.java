package com.foodhub.fulfilment.controller;

import com.foodhub.fulfilment.dto.DeliveryStaffRequest;
import com.foodhub.fulfilment.dto.DeliveryStaffResponse;
import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.dto.PagedResponse;
import com.foodhub.fulfilment.service.DeliveryStaffService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/fulfilment/delivery-staff")
@Tag(name = "Delivery Staff Controller", description = "Delivery staff and their assigned orders")
public class DeliveryStaffController {

    private static final String DEFAULT_PAGE_SIZE = "20";

    private final DeliveryStaffService staffService;

    public DeliveryStaffController(DeliveryStaffService staffService) {
        this.staffService = staffService;
    }

    @PostMapping
    @Operation(summary = "Create delivery staff member", description = "New staff start available")
    public ResponseEntity<DeliveryStaffResponse> createStaff(@Valid @RequestBody DeliveryStaffRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(staffService.createStaff(request));
    }

    @GetMapping
    @Operation(summary = "List delivery staff", description = "available=true lists only staff free for a delivery")
    public ResponseEntity<PagedResponse<DeliveryStaffResponse>> listStaff(
            @RequestParam(required = false) Boolean available,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be 0 or greater") int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE)
            @Min(value = 1, message = "size must be at least 1")
            @Max(value = DeliveryStaffService.MAX_PAGE_SIZE, message = "size must not exceed 100") int size) {
        return ResponseEntity.ok(staffService.listStaff(available, page, size));
    }

    @GetMapping("/{id}/orders")
    @Operation(summary = "List a staff member's orders", description = "Current and past assignments, newest first")
    public ResponseEntity<PagedResponse<FulfilmentResponse>> listStaffOrders(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be 0 or greater") int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE)
            @Min(value = 1, message = "size must be at least 1")
            @Max(value = DeliveryStaffService.MAX_PAGE_SIZE, message = "size must not exceed 100") int size) {
        return ResponseEntity.ok(staffService.listStaffOrders(id, page, size));
    }
}
