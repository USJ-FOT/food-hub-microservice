package com.foodhub.fulfilment.consumer;

import com.foodhub.fulfilment.enums.FulfilmentType;
import com.foodhub.fulfilment.event.OrderCreatedEventPayload;
import com.foodhub.fulfilment.service.FulfilmentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Keeps the local copy of each order's fulfilment type and delivery address,
 * from order-service's order.created event. Invalid events are logged and
 * skipped (they would fail the same way on retry). Redelivery is harmless:
 * the same values are simply written again.
 */
@Component
public class OrderCreatedConsumer {

    public static final String TOPIC_ORDER_CREATED = "order.created";
    static final int MAX_ADDRESS_LENGTH = 255;

    private static final Logger log = LoggerFactory.getLogger(OrderCreatedConsumer.class);

    private final FulfilmentService fulfilmentService;

    public OrderCreatedConsumer(FulfilmentService fulfilmentService) {
        this.fulfilmentService = fulfilmentService;
    }

    @KafkaListener(
            topics = TOPIC_ORDER_CREATED,
            groupId = "${foodhub.kafka.consumer-group:foodhub-fulfilment-group}",
            containerFactory = "orderCreatedListenerFactory",
            autoStartup = "${foodhub.kafka.auto-startup:true}"
    )
    public void onOrderCreated(OrderCreatedEventPayload event) {
        if (event == null || event.getOrderId() == null) {
            log.warn("Skipping order.created event without an orderId");
            return;
        }

        FulfilmentType type = parseType(event.getFulfillmentType());
        if (type == null) {
            log.warn("Skipping order.created event for order {}: unknown fulfilment type", event.getOrderId());
            return;
        }

        String address = event.getDeliveryAddress();
        if (address != null && address.length() > MAX_ADDRESS_LENGTH) {
            log.warn("Skipping order.created event for order {}: delivery address too long", event.getOrderId());
            return;
        }

        fulfilmentService.recordOrderDetails(event.getOrderId(), type, address);
    }

    private FulfilmentType parseType(String value) {
        if (value == null) {
            return null;
        }
        try {
            return FulfilmentType.valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
