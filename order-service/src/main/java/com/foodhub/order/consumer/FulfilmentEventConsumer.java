package com.foodhub.order.consumer;

import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.event.FulfilmentStatusEventPayload;
import com.foodhub.order.exception.InvalidOrderException;
import com.foodhub.order.exception.ResourceNotFoundException;
import com.foodhub.order.service.OrderStatusService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class FulfilmentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(FulfilmentEventConsumer.class);

    private final OrderStatusService orderStatusService;

    public FulfilmentEventConsumer(OrderStatusService orderStatusService) {
        this.orderStatusService = orderStatusService;
    }

    @KafkaListener(
            topics = "fulfilment.status-changed",
            groupId = "${foodhub.kafka.fulfilment-consumer-group:foodhub-order-fulfilment-group}",
            containerFactory = "fulfilmentStatusKafkaListenerContainerFactory"
    )
    public void consumeFulfilmentStatusEvent(FulfilmentStatusEventPayload payload) {
        if (payload == null || payload.getOrderId() == null || payload.getStatus() == null) {
            log.warn("Received invalid FulfilmentStatusEventPayload with missing orderId or status");
            return;
        }

        OrderStatus targetStatus = resolveTargetOrderStatus(payload.getStatus());
        if (targetStatus == null) {
            log.debug("Ignoring fulfilment status '{}' for order {}", payload.getStatus(), payload.getOrderId());
            return;
        }

        try {
            log.info("Syncing order {} to {} from fulfilment {} (eventId={})",
                    payload.getOrderId(), targetStatus, payload.getFulfilmentId(), payload.getEventId());
            orderStatusService.syncOrderStatusFromEvent(payload.getOrderId(), targetStatus, "fulfilment-service");
        } catch (ResourceNotFoundException | InvalidOrderException ex) {
            log.warn("Cannot sync fulfilment status {} for order {}: {}",
                    targetStatus, payload.getOrderId(), ex.getMessage());
        }
    }

    private OrderStatus resolveTargetOrderStatus(String fulfilmentStatus) {
        String normalized = fulfilmentStatus.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "OUT_FOR_DELIVERY" -> OrderStatus.OUT_FOR_DELIVERY;
            case "DELIVERED" -> OrderStatus.DELIVERED;
            case "COLLECTED" -> OrderStatus.COLLECTED;
            default -> null;
        };
    }
}
