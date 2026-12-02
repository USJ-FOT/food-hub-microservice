package com.foodhub.payment.controller;

import com.foodhub.payment.dto.response.ApiResponse;
import com.foodhub.payment.service.StripeWebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments/webhook")
@RequiredArgsConstructor
@Tag(name = "Stripe Webhook Controller", description = "Endpoint for receiving verified Stripe webhook events")
public class StripeWebhookController {

    private final StripeWebhookService stripeWebhookService;

    @PostMapping("/stripe")
    @Operation(summary = "Handle Stripe webhook events")
    public ResponseEntity<ApiResponse<Void>> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader(value = "Stripe-Signature", required = false) String signatureHeader) {
        stripeWebhookService.handleWebhook(payload, signatureHeader);
        return ResponseEntity.ok(ApiResponse.success("Webhook processed successfully", null));
    }
}
