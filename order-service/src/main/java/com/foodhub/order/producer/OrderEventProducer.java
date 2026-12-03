package com.foodhub.order.producer;

import com.foodhub.order.config.KafkaTopicConfig;
import com.foodhub.order.event.OrderCancelledEvent;
import com.foodhub.order.event.OrderConfirmedEvent;
import com.foodhub.order.event.OrderCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class OrderEventProducer {

    private static final Logger log = LoggerFactory.getLogger(OrderEventProducer.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public OrderEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void sendOrderCreatedEvent(OrderCreatedEvent event) {
        String key = event.getOrderId() != null ? String.valueOf(event.getOrderId()) : event.getOrderNumber();
        log.info("Publishing OrderCreatedEvent to topic '{}' with key '{}': Order ID {}",
                KafkaTopicConfig.TOPIC_ORDER_CREATED, key, event.getOrderId());

        kafkaTemplate.send(KafkaTopicConfig.TOPIC_ORDER_CREATED, key, event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish OrderCreatedEvent for order {}: {}",
                                event.getOrderNumber(), ex.getMessage(), ex);
                    } else {
                        log.info("Successfully published OrderCreatedEvent for order {} at offset {}",
                                event.getOrderNumber(), result.getRecordMetadata().offset());
                    }
                });
    }

    public void sendOrderCancelledEvent(OrderCancelledEvent event) {
        String key = event.getOrderId() != null ? String.valueOf(event.getOrderId()) : event.getOrderNumber();
        log.info("Publishing OrderCancelledEvent to topic '{}' with key '{}': Order ID {}",
                KafkaTopicConfig.TOPIC_ORDER_CANCELLED, key, event.getOrderId());

        kafkaTemplate.send(KafkaTopicConfig.TOPIC_ORDER_CANCELLED, key, event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish OrderCancelledEvent for order {}: {}",
                                event.getOrderNumber(), ex.getMessage(), ex);
                    } else {
                        log.info("Successfully published OrderCancelledEvent for order {} at offset {}",
                                event.getOrderNumber(), result.getRecordMetadata().offset());
                    }
                });
    }

    public void sendOrderConfirmedEvent(OrderConfirmedEvent event) {
        String key = event.getOrderId() != null ? String.valueOf(event.getOrderId()) : event.getOrderNumber();
        log.info("Publishing OrderConfirmedEvent to topic '{}' with key '{}': Order ID {}",
                KafkaTopicConfig.TOPIC_ORDER_CONFIRMED, key, event.getOrderId());

        kafkaTemplate.send(KafkaTopicConfig.TOPIC_ORDER_CONFIRMED, key, event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish OrderConfirmedEvent for order {}: {}",
                                event.getOrderNumber(), ex.getMessage(), ex);
                    } else {
                        log.info("Successfully published OrderConfirmedEvent for order {} at offset {}",
                                event.getOrderNumber(), result.getRecordMetadata().offset());
                    }
                });
    }

    public void sendOrderStatusUpdatedEvent(com.foodhub.order.event.OrderStatusUpdatedEvent event) {
        if ("CANCELLED".equalsIgnoreCase(event.getNewStatus())) {
            sendOrderCancelledEvent(new OrderCancelledEvent(
                    event.getOrderId(),
                    event.getOrderNumber(),
                    "Order cancelled via status workflow"
            ));
        }
    }
}
