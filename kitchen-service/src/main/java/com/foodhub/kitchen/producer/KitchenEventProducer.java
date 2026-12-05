package com.foodhub.kitchen.producer;

import com.foodhub.kitchen.event.KitchenTicketStatusEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class KitchenEventProducer {

    public static final String TOPIC_KITCHEN_TICKET_STATUS_CHANGED = "kitchen.ticket.status-changed";

    private static final Logger log = LoggerFactory.getLogger(KitchenEventProducer.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public KitchenEventProducer(@Qualifier("kitchenKafkaTemplate") KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishTicketStatusChanged(KitchenTicketStatusEvent event) {
        if (event == null || event.getOrderId() == null) {
            return;
        }
        String key = event.getOrderId().toString();
        log.info("Publishing KitchenTicketStatusEvent ({} -> {}) for order {} to topic '{}'",
                event.getPreviousStatus(), event.getStatus(), key, TOPIC_KITCHEN_TICKET_STATUS_CHANGED);

        try {
            kafkaTemplate.send(TOPIC_KITCHEN_TICKET_STATUS_CHANGED, key, event)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish KitchenTicketStatusEvent for order {}: {}",
                                    key, ex.getMessage(), ex);
                        } else {
                            log.info("Published KitchenTicketStatusEvent ({}) for order {} at offset {}",
                                    event.getStatus(), key, result.getRecordMetadata().offset());
                        }
                    });
        } catch (Exception ex) {
            log.error("Unable to dispatch KitchenTicketStatusEvent for order {}: {}", key, ex.getMessage(), ex);
        }
    }
}
