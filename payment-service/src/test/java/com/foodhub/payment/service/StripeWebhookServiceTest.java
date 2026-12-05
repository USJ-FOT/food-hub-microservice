package com.foodhub.payment.service;

import com.foodhub.payment.config.KafkaConfig;
import com.foodhub.payment.config.StripeConfig;
import com.foodhub.payment.entity.Payment;
import com.foodhub.payment.entity.ProcessedWebhookEvent;
import com.foodhub.payment.enums.PaymentStatus;
import com.foodhub.payment.exception.PaymentProcessingException;
import com.foodhub.payment.repository.PaymentRepository;
import com.foodhub.payment.repository.ProcessedWebhookEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StripeWebhookServiceTest {

    private static final String WEBHOOK_SECRET = "whsec_test_secret_12345";

    @Mock
    private StripeConfig stripeConfig;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private ProcessedWebhookEventRepository processedWebhookEventRepository;
    @Mock
    private PaymentEventService paymentEventService;

    @InjectMocks
    private StripeWebhookService stripeWebhookService;

    @BeforeEach
    void setUp() {
        lenient().when(stripeConfig.getWebhookSecret()).thenReturn(WEBHOOK_SECRET);
    }

    @Test
    void handleWebhook_rejectsMissingOrInvalidSignature() {
        assertThrows(PaymentProcessingException.class,
                () -> stripeWebhookService.handleWebhook("{}", null));

        assertThrows(PaymentProcessingException.class,
                () -> stripeWebhookService.handleWebhook("{}", "t=123,v1=invalidsignature"));
    }

    @Test
    void handleWebhook_processesPaymentSucceededAndPublishesEvent() throws Exception {
        String payload = """
                {
                  "id": "evt_success_1",
                  "object": "event",
                  "api_version": "2024-06-20",
                  "type": "payment_intent.succeeded",
                  "data": {
                    "object": {
                      "id": "pi_123",
                      "object": "payment_intent",
                      "latest_charge": "ch_456"
                    }
                  }
                }
                """;
        String signature = generateStripeSignature(payload, WEBHOOK_SECRET);

        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .orderId(UUID.randomUUID())
                .customerId(UUID.randomUUID())
                .amount(new BigDecimal("2500.00"))
                .refundedAmount(BigDecimal.ZERO)
                .currency("LKR")
                .paymentMethod("CARD")
                .paymentStatus(PaymentStatus.PENDING)
                .stripePaymentIntentId("pi_123")
                .build();

        when(processedWebhookEventRepository.existsByStripeEventId("evt_success_1")).thenReturn(false);
        when(paymentRepository.findByStripePaymentIntentId("pi_123")).thenReturn(Optional.of(payment));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        stripeWebhookService.handleWebhook(payload, signature);

        assertEquals(PaymentStatus.SUCCEEDED, payment.getPaymentStatus());
        assertEquals("ch_456", payment.getStripeChargeId());
        assertNotNull(payment.getPaidAt());
        verify(paymentEventService).recordPaymentEvent(
                eq(KafkaConfig.TOPIC_PAYMENT_SUCCEEDED), eq("PaymentSucceededEvent"), eq(payment));
        verify(processedWebhookEventRepository).save(any(ProcessedWebhookEvent.class));
    }

    @Test
    void handleWebhook_processesPaymentFailedAndPublishesEvent() throws Exception {
        String payload = """
                {
                  "id": "evt_fail_1",
                  "object": "event",
                  "api_version": "2024-06-20",
                  "type": "payment_intent.payment_failed",
                  "data": {
                    "object": {
                      "id": "pi_fail_123",
                      "object": "payment_intent",
                      "last_payment_error": {
                        "message": "Your card was declined."
                      }
                    }
                  }
                }
                """;
        String signature = generateStripeSignature(payload, WEBHOOK_SECRET);

        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .orderId(UUID.randomUUID())
                .customerId(UUID.randomUUID())
                .amount(new BigDecimal("1500.00"))
                .refundedAmount(BigDecimal.ZERO)
                .currency("LKR")
                .paymentMethod("CARD")
                .paymentStatus(PaymentStatus.PENDING)
                .stripePaymentIntentId("pi_fail_123")
                .build();

        when(processedWebhookEventRepository.existsByStripeEventId("evt_fail_1")).thenReturn(false);
        when(paymentRepository.findByStripePaymentIntentId("pi_fail_123")).thenReturn(Optional.of(payment));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        stripeWebhookService.handleWebhook(payload, signature);

        assertEquals(PaymentStatus.FAILED, payment.getPaymentStatus());
        assertEquals("Your card was declined.", payment.getFailureReason());
        verify(paymentEventService).recordPaymentEvent(
                eq(KafkaConfig.TOPIC_PAYMENT_FAILED), eq("PaymentFailedEvent"), eq(payment));
    }

    @Test
    void handleWebhook_skipsAlreadyProcessedEventIdempotently() throws Exception {
        String payload = """
                {
                  "id": "evt_dup_1",
                  "object": "event",
                  "api_version": "2024-06-20",
                  "type": "payment_intent.succeeded",
                  "data": {
                    "object": {
                      "id": "pi_dup_123",
                      "object": "payment_intent"
                    }
                  }
                }
                """;
        String signature = generateStripeSignature(payload, WEBHOOK_SECRET);

        when(processedWebhookEventRepository.existsByStripeEventId("evt_dup_1")).thenReturn(true);

        stripeWebhookService.handleWebhook(payload, signature);

        verifyNoInteractions(paymentRepository, paymentEventService);
        verify(processedWebhookEventRepository, never()).save(any());
    }

    private String generateStripeSignature(String payload, String secret) throws Exception {
        long timestamp = Instant.now().getEpochSecond();
        String signedPayload = timestamp + "." + payload;
        Mac sha256Hmac = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        sha256Hmac.init(secretKey);
        byte[] hash = sha256Hmac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8));
        String signatureHex = HexFormat.of().formatHex(hash);
        return "t=" + timestamp + ",v1=" + signatureHex;
    }
}
