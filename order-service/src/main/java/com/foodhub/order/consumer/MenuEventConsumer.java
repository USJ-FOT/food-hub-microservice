package com.foodhub.order.consumer;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.foodhub.order.event.MenuItemEventPayload;
import com.foodhub.order.service.OrderMenuProjectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
public class MenuEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(MenuEventConsumer.class);

    private final OrderMenuProjectionService projectionService;
    private final ObjectMapper objectMapper;

    public MenuEventConsumer(OrderMenuProjectionService projectionService) {
        this.projectionService = projectionService;
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    @KafkaListener(
            topics = {
                    "menu.item.created",
                    "menu.item.updated",
                    "menu.item.availability-changed",
                    "menu.item.deleted"
            },
            groupId = "${spring.kafka.consumer.group-id:foodhub-order-menu-group}"
    )
    public void consumeMenuEvent(MenuItemEventPayload payload) {
        try {
            projectionService.processMenuEvent(payload);
        } catch (Exception e) {
            log.error("Failed to process consumed menu event: {}", e.getMessage(), e);
        }
    }
}
