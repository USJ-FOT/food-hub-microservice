package com.foodhub.payment.repository;

import com.foodhub.payment.entity.Payment;
import com.foodhub.payment.entity.ProcessedWebhookEvent;
import com.foodhub.payment.enums.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
class PaymentRepositoryTest {

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private ProcessedWebhookEventRepository processedWebhookEventRepository;

    @Test
    void shouldPersistAndQueryPaymentsByOrderCustomerAndStripeIntent() {
        UUID orderId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        Payment payment = Payment.builder()
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("2500.00"))
                .refundedAmount(BigDecimal.ZERO)
                .currency("LKR")
                .paymentMethod("CARD")
                .paymentStatus(PaymentStatus.PENDING)
                .stripePaymentIntentId("pi_test_123")
                .idempotencyKey("idem_123")
                .build();

        Payment saved = paymentRepository.save(payment);
        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());

        assertTrue(paymentRepository.findByStripePaymentIntentId("pi_test_123").isPresent());
        assertTrue(paymentRepository.findByIdempotencyKey("idem_123").isPresent());
        assertEquals(1, paymentRepository.findByOrderIdOrderByCreatedAtDesc(orderId).size());
        assertTrue(paymentRepository.existsByOrderIdAndPaymentStatusIn(
                orderId, List.of(PaymentStatus.PENDING, PaymentStatus.SUCCEEDED)));

        Page<Payment> customerPage = paymentRepository.findByCustomerIdOrderByCreatedAtDesc(
                customerId, PageRequest.of(0, 10));
        assertEquals(1, customerPage.getTotalElements());
    }

    @Test
    void shouldTrackProcessedWebhookEvents() {
        processedWebhookEventRepository.save(ProcessedWebhookEvent.builder()
                .stripeEventId("evt_test_999")
                .eventType("payment_intent.succeeded")
                .processedAt(LocalDateTime.now())
                .build());

        assertTrue(processedWebhookEventRepository.existsByStripeEventId("evt_test_999"));
        assertFalse(processedWebhookEventRepository.existsByStripeEventId("evt_unknown"));
    }
}
