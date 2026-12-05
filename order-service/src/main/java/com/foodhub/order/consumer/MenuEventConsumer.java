package com.foodhub.order.consumer;

import com.foodhub.order.event.MenuItemEventPayload;
import com.foodhub.order.service.OrderMenuProjectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class MenuEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(MenuEventConsumer.class);

    private final OrderMenuProjectionService projectionService;

    public MenuEventConsumer(OrderMenuProjectionService projectionService) {
        this.projectionService = projectionService;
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
        log.debug("Consumed menu event for item {}", payload != null ? payload.getMenuItemId() : null);
        projectionService.processMenuEvent(payload);
    }
}
