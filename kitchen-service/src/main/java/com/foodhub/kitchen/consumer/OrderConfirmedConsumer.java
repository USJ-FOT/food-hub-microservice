package com.foodhub.kitchen.consumer;

import com.foodhub.kitchen.dto.KitchenTicketItemRequest;
import com.foodhub.kitchen.dto.KitchenTicketRequest;
import com.foodhub.kitchen.event.OrderConfirmedEventPayload;
import com.foodhub.kitchen.exception.DuplicateResourceException;
import com.foodhub.kitchen.service.KitchenTicketService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Creates a kitchen ticket when order-service confirms an order.
 * Idempotent: a redelivered event for an order that already has a ticket is ignored.
 * Invalid events are logged and skipped, never retried (they would fail the same way).
 */
@Component
public class OrderConfirmedConsumer {

    public static final String TOPIC_ORDER_CONFIRMED = "order.confirmed";

    private static final Logger log = LoggerFactory.getLogger(OrderConfirmedConsumer.class);

    private final KitchenTicketService ticketService;
    private final Validator validator;

    public OrderConfirmedConsumer(KitchenTicketService ticketService, Validator validator) {
        this.ticketService = ticketService;
        this.validator = validator;
    }

    @KafkaListener(
            topics = TOPIC_ORDER_CONFIRMED,
            groupId = "${foodhub.kafka.consumer-group:foodhub-kitchen-group}",
            containerFactory = "orderConfirmedListenerFactory",
            autoStartup = "${foodhub.kafka.auto-startup:true}"
    )
    public void onOrderConfirmed(OrderConfirmedEventPayload event) {
        if (event == null || event.getOrderId() == null) {
            log.warn("Skipping order.confirmed event without an orderId");
            return;
        }

        KitchenTicketRequest request = toTicketRequest(event);
        Set<ConstraintViolation<KitchenTicketRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            Set<String> fields = new TreeSet<>();
            violations.forEach(v -> fields.add(v.getPropertyPath().toString()));
            log.warn("Skipping invalid order.confirmed event for order {}: invalid fields {}",
                    event.getOrderId(), fields);
            return;
        }

        try {
            ticketService.createTicket(request);
        } catch (DuplicateResourceException ex) {
            log.info("Kitchen ticket already exists for order {}; event ignored", event.getOrderId());
        }
    }

    private KitchenTicketRequest toTicketRequest(OrderConfirmedEventPayload event) {
        KitchenTicketRequest request = new KitchenTicketRequest();
        request.setOrderId(event.getOrderId());
        request.setSpecialInstructions(event.getSpecialInstructions());
        // Only scheduled orders carry a scheduled time; ASAP orders stay null
        if (Boolean.TRUE.equals(event.getScheduledOrder())) {
            request.setScheduledTime(event.getScheduledFor());
        }
        List<OrderConfirmedEventPayload.Item> items = event.getItems();
        request.setItems(items == null ? null : items.stream()
                .map(item -> item == null ? null : new KitchenTicketItemRequest(
                        item.getMenuItemName(), item.getQuantity(), item.getSpecialInstructions()))
                .toList());
        return request;
    }
}
