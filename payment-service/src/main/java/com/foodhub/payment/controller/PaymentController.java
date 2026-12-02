package com.foodhub.payment.controller;

import com.foodhub.payment.dto.request.CreatePaymentRequest;
import com.foodhub.payment.dto.request.RefundRequest;
import com.foodhub.payment.dto.response.ApiResponse;
import com.foodhub.payment.dto.response.PaymentResponse;
import com.foodhub.payment.dto.response.RefundResponse;
import com.foodhub.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Tag(name = "Payment Controller", description = "Endpoints for initiating, retrieving, cancelling, and refunding payments")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    @Operation(summary = "Create and initiate a payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> createPayment(
            @Valid @RequestBody CreatePaymentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        PaymentResponse response = paymentService.createPayment(request, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Payment initiated successfully", response));
    }

    @GetMapping("/{paymentId}")
    @Operation(summary = "Get payment details by ID")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPaymentById(@PathVariable UUID paymentId) {
        PaymentResponse response = paymentService.getPaymentById(paymentId);
        return ResponseEntity.ok(ApiResponse.success("Payment retrieved successfully", response));
    }

    @GetMapping("/order/{orderId}")
    @Operation(summary = "Get payment records for an order")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> getPaymentsByOrderId(@PathVariable UUID orderId) {
        List<PaymentResponse> responses = paymentService.getPaymentsByOrderId(orderId);
        return ResponseEntity.ok(ApiResponse.success("Order payments retrieved successfully", responses));
    }

    @GetMapping("/customer/{customerId}")
    @Operation(summary = "Get customer payment history with pagination")
    public ResponseEntity<ApiResponse<Page<PaymentResponse>>> getPaymentHistory(
            @PathVariable UUID customerId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<PaymentResponse> page = paymentService.getPaymentHistoryByCustomerId(customerId, pageable);
        return ResponseEntity.ok(ApiResponse.success("Customer payment history retrieved successfully", page));
    }

    @PostMapping("/{paymentId}/cancel")
    @Operation(summary = "Cancel a pending payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> cancelPayment(@PathVariable UUID paymentId) {
        PaymentResponse response = paymentService.cancelPayment(paymentId);
        return ResponseEntity.ok(ApiResponse.success("Payment cancelled successfully", response));
    }

    @PostMapping("/{paymentId}/refund")
    @Operation(summary = "Refund a succeeded payment (full or partial)")
    public ResponseEntity<ApiResponse<RefundResponse>> refundPayment(
            @PathVariable UUID paymentId,
            @Valid @RequestBody(required = false) RefundRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        RefundResponse response = paymentService.refundPayment(paymentId, request, idempotencyKey);
        return ResponseEntity.ok(ApiResponse.success("Refund processed successfully", response));
    }

    @GetMapping("/{paymentId}/refunds")
    @Operation(summary = "Get refunds for a payment")
    public ResponseEntity<ApiResponse<List<RefundResponse>>> getRefundsByPaymentId(@PathVariable UUID paymentId) {
        List<RefundResponse> responses = paymentService.getRefundsByPaymentId(paymentId);
        return ResponseEntity.ok(ApiResponse.success("Payment refunds retrieved successfully", responses));
    }
}
