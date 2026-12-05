package com.foodhub.fulfilment.consumer;

import com.foodhub.fulfilment.dto.FulfilmentRequest;
import com.foodhub.fulfilment.event.KitchenTicketStatusEventPayload;
import com.foodhub.fulfilment.exception.DuplicateResourceException;
import com.foodhub.fulfilment.service.FulfilmentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Reliable fallback for creating a fulfilment record when kitchen-service marks a ticket READY.
 * Complements kitchen-service's synchronous REST call: if REST already created the record,
 * DuplicateResourceException is ignored idempotently; if REST failed (e.g. fulfilment-service
 * was temporarily unreachable), Kafka ensures the fulfilment record is still created.
 */
@Component
public class KitchenTicketStatusConsumer {

    public static final String TOPIC_KITCHEN_TICKET_STATUS_CHANGED = "kitchen.ticket.status-changed";

    private static final Logger log = LoggerFactory.getLogger(KitchenTicketStatusConsumer.class);

    private final FulfilmentService fulfilmentService;

    public KitchenTicketStatusConsumer(FulfilmentService fulfilmentService) {
        this.fulfilmentService = fulfilmentService;
    }

    @KafkaListener(
            topics = TOPIC_KITCHEN_TICKET_STATUS_CHANGED,
            groupId = "${foodhub.kafka.consumer-group:foodhub-fulfilment-group}",
            containerFactory = "kitchenTicketListenerFactory",
            autoStartup = "${foodhub.kafka.auto-startup:true}"
    )
    public void onKitchenTicketStatusChanged(KitchenTicketStatusEventPayload event) {
        if (event == null || event.getOrderId() == null || event.getStatus() == null) {
            log.warn("Skipping invalid kitchen.ticket.status-changed event");
            return;
        }
        if (!"READY".equalsIgnoreCase(event.getStatus().trim())) {
            log.debug("Ignoring kitchen status '{}' for order {}", event.getStatus(), event.getOrderId());
            return;
        }

        try {
            fulfilmentService.createFulfilment(new FulfilmentRequest(event.getOrderId(), null, null));
            log.info("Created fulfilment record for READY order {} from kitchen event", event.getOrderId());
        } catch (DuplicateResourceException ex) {
            log.debug("Fulfilment record already exists for order {} (already created via REST or prior event)",
                    event.getOrderId());
        }
    }
}
