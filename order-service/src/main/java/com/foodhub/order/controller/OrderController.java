package com.foodhub.order.controller;

import com.foodhub.order.dto.OrderRequest;
import com.foodhub.order.dto.OrderResponse;
import com.foodhub.order.dto.PaymentStatusUpdateRequest;
import com.foodhub.order.enums.FulfillmentType;
import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Order Controller", description = "Endpoints for managing food orders in FoodHub")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Operation(summary = "Create a new order", description = "Validates items with local menu projection, calculates totals, and creates an order")
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody OrderRequest request) {
        OrderResponse response = orderService.createOrder(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get all orders", description = "Retrieves all customer orders")
    public ResponseEntity<List<OrderResponse>> getAllOrders() {
        return ResponseEntity.ok(orderService.getAllOrders());
    }

    @GetMapping("/paged")
    @Operation(summary = "Get paged orders", description = "Retrieves orders with pagination and sorting")
    public ResponseEntity<Page<OrderResponse>> getAllOrdersPaged(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(orderService.getAllOrdersPaged(pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get order by ID", description = "Retrieves an order and its items by its primary key ID")
    public ResponseEntity<OrderResponse> getOrderById(@PathVariable UUID id) {
        return ResponseEntity.ok(orderService.getOrderById(id));
    }

    @GetMapping("/number/{orderNumber}")
    @Operation(summary = "Get order by order number", description = "Retrieves an order by its unique reference number")
    public ResponseEntity<OrderResponse> getOrderByOrderNumber(@PathVariable String orderNumber) {
        return ResponseEntity.ok(orderService.getOrderByOrderNumber(orderNumber));
    }

    @GetMapping("/customer")
    @Operation(summary = "Get orders by customer email", description = "Retrieves order history for a specific customer email")
    public ResponseEntity<List<OrderResponse>> getOrdersByCustomerEmail(@RequestParam String email) {
        return ResponseEntity.ok(orderService.getOrdersByCustomerEmail(email));
    }

    @GetMapping("/status/{status}")
    @Operation(summary = "Get orders by status", description = "Retrieves orders filtered by their order status")
    public ResponseEntity<List<OrderResponse>> getOrdersByStatus(@PathVariable OrderStatus status) {
        return ResponseEntity.ok(orderService.getOrdersByStatus(status));
    }

    @GetMapping("/fulfillment/{type}")
    @Operation(summary = "Get orders by fulfillment type", description = "Retrieves orders filtered by COLLECTION or DELIVERY")
    public ResponseEntity<List<OrderResponse>> getOrdersByFulfillmentType(@PathVariable FulfillmentType type) {
        return ResponseEntity.ok(orderService.getOrdersByFulfillmentType(type));
    }

    @GetMapping("/scheduled")
    @Operation(summary = "Get upcoming scheduled orders", description = "Retrieves scheduled orders sorted by scheduled time ascending")
    public ResponseEntity<List<OrderResponse>> getScheduledOrders() {
        return ResponseEntity.ok(orderService.getScheduledOrders());
    }

    @GetMapping("/search")
    @Operation(summary = "Search orders", description = "Searches orders by order number, customer name, email, or phone")
    public ResponseEntity<List<OrderResponse>> searchOrders(@RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(orderService.searchOrders(keyword));
    }

    @GetMapping("/search/paged")
    @Operation(summary = "Search orders paged", description = "Searches orders with pagination")
    public ResponseEntity<Page<OrderResponse>> searchOrdersPaged(
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(orderService.searchOrdersPaged(keyword, pageable));
    }

    @PatchMapping("/{id}/payment-status")
    @Operation(summary = "Update payment status", description = "Updates payment status for an order")
    public ResponseEntity<OrderResponse> updatePaymentStatus(@PathVariable UUID id,
                                                            @Valid @RequestBody PaymentStatusUpdateRequest request) {
        OrderResponse response = orderService.updatePaymentStatus(id, request);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Cancel an order", description = "Cancels an order if eligible (PENDING or CONFIRMED) and publishes order.cancelled")
    public ResponseEntity<OrderResponse> cancelOrder(@PathVariable UUID id) {
        OrderResponse response = orderService.cancelOrder(id);
        return ResponseEntity.ok(response);
    }
}
