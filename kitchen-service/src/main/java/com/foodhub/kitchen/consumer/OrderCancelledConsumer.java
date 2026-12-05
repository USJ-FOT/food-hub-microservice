package com.foodhub.kitchen.consumer;

import com.foodhub.kitchen.event.OrderCancelledEventPayload;
import com.foodhub.kitchen.service.KitchenTicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Cancels a RECEIVED kitchen ticket when order-service cancels a confirmed order.
 */
@Component
public class OrderCancelledConsumer {

    public static final String TOPIC_ORDER_CANCELLED = "order.cancelled";

    private static final Logger log = LoggerFactory.getLogger(OrderCancelledConsumer.class);

    private final KitchenTicketService ticketService;

    public OrderCancelledConsumer(KitchenTicketService ticketService) {
        this.ticketService = ticketService;
    }

    @KafkaListener(
            topics = TOPIC_ORDER_CANCELLED,
            groupId = "${foodhub.kafka.consumer-group:foodhub-kitchen-group}",
            containerFactory = "orderCancelledListenerFactory",
            autoStartup = "${foodhub.kafka.auto-startup:true}"
    )
    public void onOrderCancelled(OrderCancelledEventPayload event) {
        if (event == null || event.getOrderId() == null) {
            log.warn("Skipping order.cancelled event without an orderId");
            return;
        }
        ticketService.cancelTicketByOrderId(event.getOrderId());
    }
}
