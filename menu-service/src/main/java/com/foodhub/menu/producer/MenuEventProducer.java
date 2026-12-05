package com.foodhub.menu.producer;

import com.foodhub.menu.config.KafkaTopicConfig;
import com.foodhub.menu.event.MenuItemEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class MenuEventProducer {

    private static final Logger log = LoggerFactory.getLogger(MenuEventProducer.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public MenuEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishMenuItemEvent(MenuItemEvent event) {
        String topic = determineTopic(event.getEventType());
        String key = event.getMenuItemId() != null ? String.valueOf(event.getMenuItemId()) : "UNKNOWN";

        log.info("Publishing MenuItemEvent [{}] (v{}) to topic '{}' with key '{}'",
                event.getEventType(), event.getEventVersion(), topic, key);

        kafkaTemplate.send(topic, key, event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish MenuItemEvent for item {}: {}",
                                event.getMenuItemId(), ex.getMessage(), ex);
                    } else {
                        log.info("Successfully published MenuItemEvent [{}] for item {} at offset {}",
                                event.getEventType(), event.getMenuItemId(), result.getRecordMetadata().offset());
                    }
                });
    }

    private String determineTopic(MenuItemEvent.EventType eventType) {
        return switch (eventType) {
            case MENU_ITEM_CREATED -> KafkaTopicConfig.TOPIC_MENU_ITEM_CREATED;
            case MENU_ITEM_UPDATED -> KafkaTopicConfig.TOPIC_MENU_ITEM_UPDATED;
            case MENU_ITEM_AVAILABILITY_CHANGED -> KafkaTopicConfig.TOPIC_MENU_ITEM_AVAILABILITY_CHANGED;
            case MENU_ITEM_DELETED -> KafkaTopicConfig.TOPIC_MENU_ITEM_DELETED;
        };
    }
}
