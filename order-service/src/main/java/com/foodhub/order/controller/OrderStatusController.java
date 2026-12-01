package com.foodhub.order.controller;

import com.foodhub.order.dto.OrderResponse;
import com.foodhub.order.dto.OrderStatusResponse;
import com.foodhub.order.dto.OrderStatusUpdateRequest;
import com.foodhub.order.service.OrderStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Order Status Controller", description = "Endpoints for managing order workflow and status transitions")
public class OrderStatusController {

    private final OrderStatusService orderStatusService;

    public OrderStatusController(OrderStatusService orderStatusService) {
        this.orderStatusService = orderStatusService;
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update order status", description = "Updates order status following strict lifecycle rules")
    public ResponseEntity<OrderResponse> updateOrderStatus(@PathVariable UUID id,
                                                          @Valid @RequestBody OrderStatusUpdateRequest request) {
        OrderResponse response = orderStatusService.updateStatus(id, request);
        return ResponseEntity.ok(response);
    }
}
