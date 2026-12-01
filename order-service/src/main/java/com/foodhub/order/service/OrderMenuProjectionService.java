package com.foodhub.order.service;

import com.foodhub.order.entity.OrderMenuItem;
import com.foodhub.order.event.MenuItemEventPayload;
import com.foodhub.order.repository.OrderMenuItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class OrderMenuProjectionService {

    private static final Logger log = LoggerFactory.getLogger(OrderMenuProjectionService.class);

    private final OrderMenuItemRepository orderMenuItemRepository;

    public OrderMenuProjectionService(OrderMenuItemRepository orderMenuItemRepository) {
        this.orderMenuItemRepository = orderMenuItemRepository;
    }

    @Transactional
    public void processMenuEvent(MenuItemEventPayload event) {
        if (event == null || event.getMenuItemId() == null) {
            log.warn("Received null or invalid MenuItemEventPayload");
            return;
        }

        UUID menuItemId = event.getMenuItemId();
        Long incomingVersion = event.getEventVersion() != null ? event.getEventVersion() : 0L;
        String eventId = event.getEventId();
        String eventType = event.getEventType();

        log.info("Processing menu event [{}] for item ID {} (version: {}, eventId: {})",
                eventType, menuItemId, incomingVersion, eventId);

        Optional<OrderMenuItem> existingOpt = orderMenuItemRepository.findById(menuItemId);

        if ("MENU_ITEM_DELETED".equalsIgnoreCase(eventType)) {
            if (existingOpt.isPresent()) {
                OrderMenuItem item = existingOpt.get();
                // Mark unavailable or delete according to deletion strategy
                item.setAvailable(false);
                item.setEventVersion(incomingVersion);
                item.setLastEventId(eventId);
                item.setUpdatedAt(LocalDateTime.now());
                orderMenuItemRepository.save(item);
                log.info("Order menu projection updated: item {} marked unavailable on deletion event", menuItemId);
            }
            return;
        }

        if (existingOpt.isPresent()) {
            OrderMenuItem item = existingOpt.get();

            // Idempotency check: duplicate event check
            if (eventId != null && eventId.equals(item.getLastEventId())) {
                log.info("Duplicate menu event detected with eventId {}. Skipping processing for item {}.",
                        eventId, menuItemId);
                return;
            }

            // Out-of-order check: do not apply if older version
            if (incomingVersion < item.getEventVersion()) {
                log.warn("Out-of-order event detected for item {}. Current version: {}, incoming version: {}. Ignoring.",
                        menuItemId, item.getEventVersion(), incomingVersion);
                return;
            }

            // Apply updates
            item.setName(event.getName() != null ? event.getName() : item.getName());
            item.setDescription(event.getDescription() != null ? event.getDescription() : item.getDescription());
            if (event.getPrice() != null) {
                item.setPrice(event.getPrice());
            }
            if (event.getCategory() != null) {
                item.setCategory(event.getCategory());
            }
            if (event.getImageUrl() != null) {
                item.setImageUrl(event.getImageUrl());
            }
            if (event.getAvailable() != null) {
                item.setAvailable(event.getAvailable());
            }
            item.setEventVersion(incomingVersion);
            item.setLastEventId(eventId);
            item.setUpdatedAt(LocalDateTime.now());

            orderMenuItemRepository.save(item);
            log.info("Successfully updated order menu projection for item {}", menuItemId);
        } else {
            // New record creation in projection
            OrderMenuItem newItem = new OrderMenuItem(
                    menuItemId,
                    event.getName() != null ? event.getName() : "Item " + menuItemId,
                    event.getDescription(),
                    event.getPrice(),
                    event.getCategory(),
                    event.getImageUrl(),
                    event.getAvailable() != null ? event.getAvailable() : true,
                    incomingVersion,
                    eventId,
                    LocalDateTime.now()
            );

            orderMenuItemRepository.save(newItem);
            log.info("Successfully created order menu projection for item {}", menuItemId);
        }
    }
}
