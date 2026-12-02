package com.foodhub.order.consumer;

import com.foodhub.order.dto.PaymentStatusUpdateRequest;
import com.foodhub.order.enums.PaymentStatus;
import com.foodhub.order.event.PaymentEventPayload;
import com.foodhub.order.exception.ResourceNotFoundException;
import com.foodhub.order.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventConsumer.class);

    private final OrderService orderService;

    public PaymentEventConsumer(OrderService orderService) {
        this.orderService = orderService;
    }

    @KafkaListener(
            topics = {
                    "payment.succeeded",
                    "payment.failed",
                    "payment.refunded"
            },
            groupId = "${foodhub.kafka.payment-consumer-group:foodhub-order-payment-group}",
            containerFactory = "paymentKafkaListenerContainerFactory"
    )
    public void consumePaymentEvent(PaymentEventPayload payload) {
        if (payload == null || payload.getOrderId() == null) {
            log.warn("Received null or invalid PaymentEventPayload with missing orderId");
            return;
        }

        PaymentStatus targetStatus = resolveTargetPaymentStatus(payload);
        if (targetStatus == null) {
            log.debug("Ignoring payment event [{}] with status [{}] for order {}",
                    payload.getEventType(), payload.getPaymentStatus(), payload.getOrderId());
            return;
        }

        try {
            log.info("Updating payment status to {} for order {} from event {} (paymentId={})",
                    targetStatus, payload.getOrderId(), payload.getEventType(), payload.getPaymentId());
            orderService.updatePaymentStatus(payload.getOrderId(), new PaymentStatusUpdateRequest(targetStatus));
        } catch (ResourceNotFoundException ex) {
            log.warn("Cannot update payment status for unknown order {}: {}", payload.getOrderId(), ex.getMessage());
        }
    }

    private PaymentStatus resolveTargetPaymentStatus(PaymentEventPayload payload) {
        String eventType = payload.getEventType();
        String paymentStatus = payload.getPaymentStatus();

        if ("PaymentSucceededEvent".equalsIgnoreCase(eventType) || "SUCCEEDED".equalsIgnoreCase(paymentStatus)) {
            return PaymentStatus.PAID;
        }
        if ("PaymentFailedEvent".equalsIgnoreCase(eventType) || "FAILED".equalsIgnoreCase(paymentStatus)) {
            return PaymentStatus.FAILED;
        }
        if ("PaymentRefundedEvent".equalsIgnoreCase(eventType)) {
            if ("REFUNDED".equalsIgnoreCase(paymentStatus)) {
                return PaymentStatus.REFUNDED;
            }
            // Partial refunds leave the order's overall payment status as PAID
            return null;
        }
        return null;
    }
}
