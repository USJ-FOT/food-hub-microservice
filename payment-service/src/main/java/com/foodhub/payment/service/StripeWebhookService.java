package com.foodhub.payment.service;

import com.foodhub.payment.config.KafkaConfig;
import com.foodhub.payment.config.StripeConfig;
import com.foodhub.payment.entity.Payment;
import com.foodhub.payment.entity.ProcessedWebhookEvent;
import com.foodhub.payment.enums.PaymentStatus;
import com.foodhub.payment.exception.PaymentProcessingException;
import com.foodhub.payment.repository.PaymentRepository;
import com.foodhub.payment.repository.ProcessedWebhookEventRepository;
import com.foodhub.payment.util.CurrencyUtils;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Charge;
import com.stripe.model.Event;
import com.stripe.model.EventDataObjectDeserializer;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.net.Webhook;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class StripeWebhookService {

    private final StripeConfig stripeConfig;
    private final PaymentRepository paymentRepository;
    private final ProcessedWebhookEventRepository processedWebhookEventRepository;
    private final PaymentEventService paymentEventService;

    @Transactional
    public void handleWebhook(String payload, String signatureHeader) {
        if (!StringUtils.hasText(signatureHeader)) {
            throw new PaymentProcessingException("Missing Stripe-Signature header", HttpStatus.BAD_REQUEST);
        }
        if (!StringUtils.hasText(stripeConfig.getWebhookSecret())) {
            throw new PaymentProcessingException("Stripe webhook secret is not configured", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        Event event = verifyAndConstructEvent(payload, signatureHeader, stripeConfig.getWebhookSecret());

        if (processedWebhookEventRepository.existsByStripeEventId(event.getId())) {
            log.info("Stripe webhook event {} ({}) already processed; skipping", event.getId(), event.getType());
            return;
        }

        log.info("Processing Stripe webhook event {} of type {}", event.getId(), event.getType());

        switch (event.getType()) {
            case "payment_intent.succeeded" -> handlePaymentIntentSucceeded(event);
            case "payment_intent.payment_failed" -> handlePaymentIntentFailed(event);
            case "payment_intent.canceled" -> handlePaymentIntentCanceled(event);
            case "charge.refunded" -> handleChargeRefunded(event);
            default -> log.debug("Ignoring unhandled Stripe event type: {}", event.getType());
        }

        processedWebhookEventRepository.save(ProcessedWebhookEvent.builder()
                .stripeEventId(event.getId())
                .eventType(event.getType())
                .processedAt(LocalDateTime.now())
                .build());
    }

    protected Event verifyAndConstructEvent(String payload, String signatureHeader, String webhookSecret) {
        try {
            return Webhook.constructEvent(payload, signatureHeader, webhookSecret);
        } catch (SignatureVerificationException ex) {
            log.warn("Invalid Stripe webhook signature: {}", ex.getMessage());
            throw new PaymentProcessingException("Invalid Stripe webhook signature", HttpStatus.BAD_REQUEST, ex);
        } catch (Exception ex) {
            log.warn("Malformed Stripe webhook payload: {}", ex.getMessage());
            throw new PaymentProcessingException("Invalid Stripe webhook payload", HttpStatus.BAD_REQUEST, ex);
        }
    }

    private void handlePaymentIntentSucceeded(Event event) {
        extractPaymentIntent(event).ifPresent(intent ->
                paymentRepository.findByStripePaymentIntentId(intent.getId()).ifPresentOrElse(payment -> {
                    if (payment.getPaymentStatus() == PaymentStatus.SUCCEEDED) {
                        log.debug("Payment {} is already SUCCEEDED", payment.getId());
                        return;
                    }
                    payment.setPaymentStatus(PaymentStatus.SUCCEEDED);
                    payment.setPaidAt(LocalDateTime.now());
                    payment.setFailureReason(null);
                    if (StringUtils.hasText(intent.getLatestCharge())) {
                        payment.setStripeChargeId(intent.getLatestCharge());
                    }
                    payment = paymentRepository.save(payment);
                    paymentEventService.recordPaymentEvent(
                            KafkaConfig.TOPIC_PAYMENT_SUCCEEDED,
                            "PaymentSucceededEvent",
                            payment
                    );
                    log.info("Payment {} marked SUCCEEDED via webhook", payment.getId());
                }, () -> log.warn("No local payment found for PaymentIntent {}", intent.getId()))
        );
    }

    private void handlePaymentIntentFailed(Event event) {
        extractPaymentIntent(event).ifPresent(intent ->
                paymentRepository.findByStripePaymentIntentId(intent.getId()).ifPresentOrElse(payment -> {
                    String reason = intent.getLastPaymentError() != null
                            && StringUtils.hasText(intent.getLastPaymentError().getMessage())
                            ? intent.getLastPaymentError().getMessage()
                            : "Payment failed at gateway";

                    payment.setPaymentStatus(PaymentStatus.FAILED);
                    payment.setFailureReason(truncate(reason, 500));
                    payment = paymentRepository.save(payment);
                    paymentEventService.recordPaymentEvent(
                            KafkaConfig.TOPIC_PAYMENT_FAILED,
                            "PaymentFailedEvent",
                            payment
                    );
                    log.info("Payment {} marked FAILED via webhook: {}", payment.getId(), reason);
                }, () -> log.warn("No local payment found for PaymentIntent {}", intent.getId()))
        );
    }

    private void handlePaymentIntentCanceled(Event event) {
        extractPaymentIntent(event).ifPresent(intent ->
                paymentRepository.findByStripePaymentIntentId(intent.getId()).ifPresentOrElse(payment -> {
                    if (payment.getPaymentStatus() == PaymentStatus.CANCELLED) {
                        return;
                    }
                    payment.setPaymentStatus(PaymentStatus.CANCELLED);
                    payment = paymentRepository.save(payment);
                    paymentEventService.recordPaymentEvent(
                            KafkaConfig.TOPIC_PAYMENT_CANCELLED,
                            "PaymentCancelledEvent",
                            payment
                    );
                    log.info("Payment {} marked CANCELLED via webhook", payment.getId());
                }, () -> log.warn("No local payment found for PaymentIntent {}", intent.getId()))
        );
    }

    private void handleChargeRefunded(Event event) {
        Optional<StripeObject> objectOpt = deserializeEventObject(event);
        if (objectOpt.isEmpty() || !(objectOpt.get() instanceof Charge charge)) {
            log.warn("Unable to deserialize Charge from Stripe event {}", event.getId());
            return;
        }
        if (!StringUtils.hasText(charge.getPaymentIntent())) {
            log.warn("Charge {} has no PaymentIntent ID", charge.getId());
            return;
        }

        paymentRepository.findByStripePaymentIntentId(charge.getPaymentIntent()).ifPresentOrElse(payment -> {
            long amountRefundedSmallest = charge.getAmountRefunded() != null ? charge.getAmountRefunded() : 0L;
            BigDecimal totalRefunded = CurrencyUtils.fromSmallestUnit(amountRefundedSmallest, payment.getCurrency());
            if (payment.getRefundedAmount() != null
                    && payment.getRefundedAmount().compareTo(totalRefunded) == 0
                    && (payment.getPaymentStatus() == PaymentStatus.REFUNDED
                        || payment.getPaymentStatus() == PaymentStatus.PARTIALLY_REFUNDED)) {
                log.debug("Payment {} already reflects refunded amount {} (status {}); skipping duplicate webhook update",
                        payment.getId(), totalRefunded, payment.getPaymentStatus());
                return;
            }
            payment.setRefundedAmount(totalRefunded);
            if (payment.getRemainingRefundableAmount().compareTo(BigDecimal.ZERO) <= 0) {
                payment.setPaymentStatus(PaymentStatus.REFUNDED);
            } else if (totalRefunded.compareTo(BigDecimal.ZERO) > 0) {
                payment.setPaymentStatus(PaymentStatus.PARTIALLY_REFUNDED);
            }
            payment = paymentRepository.save(payment);
            paymentEventService.recordPaymentEvent(
                    KafkaConfig.TOPIC_PAYMENT_REFUNDED,
                    "PaymentRefundedEvent",
                    payment
            );
            log.info("Payment {} updated from charge.refunded webhook. Refunded total: {}, status: {}",
                    payment.getId(), totalRefunded, payment.getPaymentStatus());
        }, () -> log.warn("No local payment found for PaymentIntent {}", charge.getPaymentIntent()));
    }

    private Optional<PaymentIntent> extractPaymentIntent(Event event) {
        Optional<StripeObject> objectOpt = deserializeEventObject(event);
        if (objectOpt.isPresent() && objectOpt.get() instanceof PaymentIntent intent) {
            return Optional.of(intent);
        }
        log.warn("Unable to deserialize PaymentIntent from Stripe event {}", event.getId());
        return Optional.empty();
    }

    private Optional<StripeObject> deserializeEventObject(Event event) {
        EventDataObjectDeserializer deserializer = event.getDataObjectDeserializer();
        Optional<StripeObject> objectOpt = deserializer.getObject();
        if (objectOpt.isPresent()) {
            return objectOpt;
        }
        try {
            return Optional.ofNullable(deserializer.deserializeUnsafe());
        } catch (EventDataObjectDeserializationException ex) {
            log.warn("Failed to deserialize Stripe event {} data object: {}", event.getId(), ex.getMessage());
            return Optional.empty();
        }
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }
}
