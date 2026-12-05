package com.foodhub.payment.service;

import com.foodhub.payment.entity.OutboxEvent;
import com.foodhub.payment.entity.Payment;
import com.foodhub.payment.enums.OutboxStatus;
import com.foodhub.payment.event.PaymentEvent;
import com.foodhub.payment.kafka.PaymentEventProducer;
import com.foodhub.payment.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentEventService {

    private final OutboxEventRepository outboxEventRepository;
    private final PaymentEventProducer paymentEventProducer;
    private final ObjectMapper objectMapper;

    @Value("${foodhub.outbox.batch-size:50}")
    private int batchSize;

    @Value("${foodhub.outbox.max-retries:5}")
    private int maxRetries;

    @Transactional
    public void recordPaymentEvent(String topic, String eventType, Payment payment) {
        PaymentEvent event = PaymentEvent.builder()
                .eventId(UUID.randomUUID())
                .eventType(eventType)
                .paymentId(payment.getId())
                .orderId(payment.getOrderId())
                .customerId(payment.getCustomerId())
                .amount(payment.getAmount())
                .refundedAmount(payment.getRefundedAmount())
                .currency(payment.getCurrency())
                .paymentStatus(payment.getPaymentStatus())
                .failureReason(payment.getFailureReason())
                .occurredAt(LocalDateTime.now())
                .build();

        String payload = objectMapper.writeValueAsString(event);

        OutboxEvent outboxEvent = OutboxEvent.builder()
                .aggregateType("PAYMENT")
                .aggregateId(payment.getId().toString())
                .topic(topic)
                .eventType(eventType)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .build();

        outboxEventRepository.save(outboxEvent);
        log.debug("Recorded outbox event {} ({}) for payment {}", eventType, topic, payment.getId());
    }

    @Scheduled(fixedDelayString = "${foodhub.outbox.poll-interval-ms:5000}")
    @Transactional
    public void publishPendingOutboxEvents() {
        List<OutboxEvent> pendingEvents = outboxEventRepository
                .findByStatusAndRetryCountLessThanOrderByCreatedAtAsc(
                        OutboxStatus.PENDING, maxRetries, PageRequest.of(0, batchSize));

        for (OutboxEvent outboxEvent : pendingEvents) {
            try {
                PaymentEvent event = objectMapper.readValue(outboxEvent.getPayload(), PaymentEvent.class);
                String key = event.getOrderId() != null
                        ? event.getOrderId().toString()
                        : outboxEvent.getAggregateId();

                paymentEventProducer.publish(outboxEvent.getTopic(), key, event);
                outboxEvent.setStatus(OutboxStatus.PUBLISHED);
                outboxEvent.setPublishedAt(LocalDateTime.now());
                outboxEvent.setLastError(null);
            } catch (Exception ex) {
                int nextRetry = outboxEvent.getRetryCount() + 1;
                outboxEvent.setRetryCount(nextRetry);
                outboxEvent.setLastError(ex.getMessage());
                if (nextRetry >= maxRetries) {
                    outboxEvent.setStatus(OutboxStatus.FAILED);
                    log.error("Outbox event {} exceeded max retries ({}) and marked FAILED",
                            outboxEvent.getId(), maxRetries, ex);
                } else {
                    log.warn("Failed to publish outbox event {} (attempt {}/{}): {}",
                            outboxEvent.getId(), nextRetry, maxRetries, ex.getMessage());
                }
            }
            outboxEventRepository.save(outboxEvent);
        }
    }
}
