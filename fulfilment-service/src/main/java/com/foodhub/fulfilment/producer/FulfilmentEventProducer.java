package com.foodhub.fulfilment.producer;

import com.foodhub.fulfilment.event.FulfilmentStatusEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class FulfilmentEventProducer {

    public static final String TOPIC_FULFILMENT_STATUS_CHANGED = "fulfilment.status-changed";

    private static final Logger log = LoggerFactory.getLogger(FulfilmentEventProducer.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public FulfilmentEventProducer(@Qualifier("fulfilmentKafkaTemplate") KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishFulfilmentStatusChanged(FulfilmentStatusEvent event) {
        if (event == null || event.getOrderId() == null) {
            return;
        }
        String key = event.getOrderId().toString();
        log.info("Publishing FulfilmentStatusEvent ({} -> {}) for order {} to topic '{}'",
                event.getPreviousStatus(), event.getStatus(), key, TOPIC_FULFILMENT_STATUS_CHANGED);

        try {
            kafkaTemplate.send(TOPIC_FULFILMENT_STATUS_CHANGED, key, event)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish FulfilmentStatusEvent for order {}: {}",
                                    key, ex.getMessage(), ex);
                        } else {
                            log.info("Published FulfilmentStatusEvent ({}) for order {} at offset {}",
                                    event.getStatus(), key, result.getRecordMetadata().offset());
                        }
                    });
        } catch (Exception ex) {
            log.error("Unable to dispatch FulfilmentStatusEvent for order {}: {}", key, ex.getMessage(), ex);
        }
    }
}
