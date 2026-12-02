package com.foodhub.payment.service;

import com.foodhub.payment.config.KafkaConfig;
import com.foodhub.payment.entity.OutboxEvent;
import com.foodhub.payment.entity.Payment;
import com.foodhub.payment.enums.OutboxStatus;
import com.foodhub.payment.enums.PaymentStatus;
import com.foodhub.payment.event.OrderCancelledEvent;
import com.foodhub.payment.event.PaymentEvent;
import com.foodhub.payment.kafka.PaymentEventConsumer;
import com.foodhub.payment.kafka.PaymentEventProducer;
import com.foodhub.payment.repository.OutboxEventRepository;
import com.foodhub.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentEventServiceTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;
    @Mock
    private PaymentEventProducer paymentEventProducer;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private PaymentService paymentService;

    private ObjectMapper objectMapper;
    private PaymentEventService paymentEventService;

    @BeforeEach
    void setUp() {
        objectMapper = JsonMapper.builder().build();
        paymentEventService = new PaymentEventService(outboxEventRepository, paymentEventProducer, objectMapper);
        ReflectionTestUtils.setField(paymentEventService, "batchSize", 50);
        ReflectionTestUtils.setField(paymentEventService, "maxRetries", 3);
    }

    @Test
    void recordPaymentEvent_savesPendingOutboxEvent() {
        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .orderId(UUID.randomUUID())
                .customerId(UUID.randomUUID())
                .amount(new BigDecimal("1200.00"))
                .refundedAmount(BigDecimal.ZERO)
                .currency("LKR")
                .paymentStatus(PaymentStatus.SUCCEEDED)
                .build();

        paymentEventService.recordPaymentEvent(
                KafkaConfig.TOPIC_PAYMENT_SUCCEEDED, "PaymentSucceededEvent", payment);

        verify(outboxEventRepository).save(argThat(event ->
                event.getTopic().equals(KafkaConfig.TOPIC_PAYMENT_SUCCEEDED)
                        && event.getEventType().equals("PaymentSucceededEvent")
                        && event.getStatus() == OutboxStatus.PENDING
                        && event.getRetryCount() == 0));
    }

    @Test
    void publishPendingOutboxEvents_marksPublishedOnSuccess() throws Exception {
        UUID orderId = UUID.randomUUID();
        PaymentEvent event = PaymentEvent.builder()
                .eventId(UUID.randomUUID())
                .eventType("PaymentSucceededEvent")
                .paymentId(UUID.randomUUID())
                .orderId(orderId)
                .customerId(UUID.randomUUID())
                .amount(new BigDecimal("1200.00"))
                .currency("LKR")
                .paymentStatus(PaymentStatus.SUCCEEDED)
                .build();

        OutboxEvent outbox = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateType("PAYMENT")
                .aggregateId(event.getPaymentId().toString())
                .topic(KafkaConfig.TOPIC_PAYMENT_SUCCEEDED)
                .eventType("PaymentSucceededEvent")
                .payload(objectMapper.writeValueAsString(event))
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .build();

        when(outboxEventRepository.findByStatusAndRetryCountLessThanOrderByCreatedAtAsc(
                eq(OutboxStatus.PENDING), eq(3), any(Pageable.class)))
                .thenReturn(List.of(outbox));

        paymentEventService.publishPendingOutboxEvents();

        assertEquals(OutboxStatus.PUBLISHED, outbox.getStatus());
        assertNotNull(outbox.getPublishedAt());
        verify(paymentEventProducer).publish(eq(KafkaConfig.TOPIC_PAYMENT_SUCCEEDED), eq(orderId.toString()), any(PaymentEvent.class));
    }

    @Test
    void publishPendingOutboxEvents_marksFailedAfterMaxRetries() throws Exception {
        OutboxEvent outbox = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateType("PAYMENT")
                .aggregateId(UUID.randomUUID().toString())
                .topic(KafkaConfig.TOPIC_PAYMENT_FAILED)
                .eventType("PaymentFailedEvent")
                .payload("{\"eventType\":\"PaymentFailedEvent\"}")
                .status(OutboxStatus.PENDING)
                .retryCount(2)
                .build();

        when(outboxEventRepository.findByStatusAndRetryCountLessThanOrderByCreatedAtAsc(
                eq(OutboxStatus.PENDING), eq(3), any(Pageable.class)))
                .thenReturn(List.of(outbox));
        doThrow(new RuntimeException("Kafka broker unreachable"))
                .when(paymentEventProducer).publish(any(), any(), any());

        paymentEventService.publishPendingOutboxEvents();

        assertEquals(OutboxStatus.FAILED, outbox.getStatus());
        assertEquals(3, outbox.getRetryCount());
        assertEquals("Kafka broker unreachable", outbox.getLastError());
    }

    @Test
    void consumer_cancelsActivePaymentOnOrderCancelledEvent() {
        UUID orderId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        Payment activePayment = Payment.builder()
                .id(paymentId)
                .orderId(orderId)
                .paymentStatus(PaymentStatus.PENDING)
                .build();

        when(paymentRepository.findFirstByOrderIdAndPaymentStatusIn(eq(orderId), anyList()))
                .thenReturn(Optional.of(activePayment));

        PaymentEventConsumer consumer = new PaymentEventConsumer(paymentRepository, paymentService);
        consumer.handleOrderCancelled(new OrderCancelledEvent(orderId, "ORD-001", "Customer cancelled"));

        verify(paymentService).cancelPayment(paymentId);
    }
}
