package com.foodhub.payment.kafka;

import com.foodhub.payment.config.KafkaConfig;
import com.foodhub.payment.entity.Payment;
import com.foodhub.payment.enums.PaymentStatus;
import com.foodhub.payment.event.OrderCancelledEvent;
import com.foodhub.payment.repository.PaymentRepository;
import com.foodhub.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventConsumer {

    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;

    @KafkaListener(
            topics = KafkaConfig.TOPIC_ORDER_CANCELLED,
            groupId = "${spring.kafka.consumer.group-id:foodhub-payment-group}"
    )
    public void handleOrderCancelled(OrderCancelledEvent event) {
        if (event == null || event.getOrderId() == null) {
            log.warn("Received invalid OrderCancelledEvent with null orderId");
            return;
        }

        log.info("Received OrderCancelledEvent for order {}", event.getOrderId());
        Optional<Payment> activePayment = paymentRepository.findFirstByOrderIdAndPaymentStatusIn(
                event.getOrderId(),
                List.of(PaymentStatus.INITIATED, PaymentStatus.PENDING)
        );

        activePayment.ifPresentOrElse(
                payment -> {
                    log.info("Cancelling active payment {} for cancelled order {}",
                            payment.getId(), event.getOrderId());
                    paymentService.cancelPayment(payment.getId());
                },
                () -> log.debug("No active INITIATED/PENDING payment found for cancelled order {}",
                        event.getOrderId())
        );
    }
}
