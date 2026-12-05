package com.foodhub.order.consumer;

import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.event.KitchenTicketStatusEventPayload;
import com.foodhub.order.exception.InvalidOrderException;
import com.foodhub.order.exception.ResourceNotFoundException;
import com.foodhub.order.service.OrderStatusService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class KitchenEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(KitchenEventConsumer.class);

    private final OrderStatusService orderStatusService;

    public KitchenEventConsumer(OrderStatusService orderStatusService) {
        this.orderStatusService = orderStatusService;
    }

    @KafkaListener(
            topics = "kitchen.ticket.status-changed",
            groupId = "${foodhub.kafka.kitchen-consumer-group:foodhub-order-kitchen-group}",
            containerFactory = "kitchenStatusKafkaListenerContainerFactory"
    )
    public void consumeKitchenStatusEvent(KitchenTicketStatusEventPayload payload) {
        if (payload == null || payload.getOrderId() == null || payload.getStatus() == null) {
            log.warn("Received invalid KitchenTicketStatusEventPayload with missing orderId or status");
            return;
        }

        OrderStatus targetStatus = resolveTargetOrderStatus(payload.getStatus());
        if (targetStatus == null) {
            log.debug("Ignoring kitchen ticket status '{}' for order {}", payload.getStatus(), payload.getOrderId());
            return;
        }

        try {
            log.info("Syncing order {} to {} from kitchen ticket {} (eventId={})",
                    payload.getOrderId(), targetStatus, payload.getTicketId(), payload.getEventId());
            orderStatusService.syncOrderStatusFromEvent(payload.getOrderId(), targetStatus, "kitchen-service");
        } catch (ResourceNotFoundException | InvalidOrderException ex) {
            log.warn("Cannot sync kitchen status {} for order {}: {}",
                    targetStatus, payload.getOrderId(), ex.getMessage());
        }
    }

    private OrderStatus resolveTargetOrderStatus(String kitchenStatus) {
        String normalized = kitchenStatus.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "PREPARING" -> OrderStatus.PREPARING;
            case "READY" -> OrderStatus.READY;
            default -> null;
        };
    }
}
