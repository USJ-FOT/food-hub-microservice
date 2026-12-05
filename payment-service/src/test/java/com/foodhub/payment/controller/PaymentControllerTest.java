package com.foodhub.payment.controller;

import com.foodhub.payment.config.SecurityConfig;
import com.foodhub.payment.dto.request.CreatePaymentRequest;
import com.foodhub.payment.dto.response.PaymentResponse;
import com.foodhub.payment.dto.response.RefundResponse;
import com.foodhub.payment.enums.PaymentStatus;
import com.foodhub.payment.enums.RefundStatus;
import com.foodhub.payment.exception.GlobalExceptionHandler;
import com.foodhub.payment.exception.PaymentNotFoundException;
import com.foodhub.payment.exception.PaymentProcessingException;
import com.foodhub.payment.service.PaymentService;
import com.foodhub.payment.service.StripeWebhookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {PaymentController.class, StripeWebhookController.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
@ActiveProfiles("test")
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private StripeWebhookService stripeWebhookService;

    @Test
    void createPayment_returns201Created() throws Exception {
        UUID paymentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("2500.00"))
                .currency("LKR")
                .paymentMethod("CARD")
                .build();

        PaymentResponse response = PaymentResponse.builder()
                .paymentId(paymentId)
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("2500.00"))
                .currency("LKR")
                .paymentStatus(PaymentStatus.PENDING)
                .clientSecret("pi_secret_test")
                .build();

        when(paymentService.createPayment(any(CreatePaymentRequest.class), eq("idem-1")))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "idem-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.paymentId").value(paymentId.toString()))
                .andExpect(jsonPath("$.data.clientSecret").value("pi_secret_test"));
    }

    @Test
    void createPayment_returns400OnValidationFailure() throws Exception {
        String invalidJson = """
                {
                  "orderId": null,
                  "amount": -10,
                  "currency": "LK"
                }
                """;

        mockMvc.perform(post("/api/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors").isMap());
    }

    @Test
    void getPaymentById_returns404WhenNotFound() throws Exception {
        UUID missingId = UUID.randomUUID();
        when(paymentService.getPaymentById(missingId))
                .thenThrow(new PaymentNotFoundException("Payment not found with ID: " + missingId));

        mockMvc.perform(get("/api/v1/payments/{paymentId}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void getPaymentHistory_returnsPagedResults() throws Exception {
        UUID customerId = UUID.randomUUID();
        PaymentResponse item = PaymentResponse.builder()
                .paymentId(UUID.randomUUID())
                .customerId(customerId)
                .amount(new BigDecimal("1500.00"))
                .currency("LKR")
                .paymentStatus(PaymentStatus.SUCCEEDED)
                .build();

        when(paymentService.getPaymentHistoryByCustomerId(eq(customerId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item)));

        mockMvc.perform(get("/api/v1/payments/customer/{customerId}", customerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].paymentStatus").value("SUCCEEDED"));
    }

    @Test
    void refundPayment_returns200() throws Exception {
        UUID paymentId = UUID.randomUUID();
        RefundResponse refundResponse = RefundResponse.builder()
                .refundId(UUID.randomUUID())
                .paymentId(paymentId)
                .amount(new BigDecimal("500.00"))
                .currency("LKR")
                .status(RefundStatus.SUCCEEDED)
                .paymentStatus(PaymentStatus.PARTIALLY_REFUNDED)
                .build();

        when(paymentService.refundPayment(eq(paymentId), any(), any())).thenReturn(refundResponse);

        mockMvc.perform(post("/api/v1/payments/{paymentId}/refund", paymentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":500.00,\"reason\":\"Missing item\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.paymentStatus").value("PARTIALLY_REFUNDED"));
    }

    @Test
    void stripeWebhook_returns400OnInvalidSignature() throws Exception {
        doThrow(new PaymentProcessingException("Invalid Stripe webhook signature", HttpStatus.BAD_REQUEST))
                .when(stripeWebhookService).handleWebhook(any(), any());

        mockMvc.perform(post("/api/v1/payments/webhook/stripe")
                        .header("Stripe-Signature", "t=1,v1=bad")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void unsupportedMethod_returns405() throws Exception {
        mockMvc.perform(get("/api/v1/payments"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false));
    }
}
