package com.foodhub.fulfilment.consumer;

import com.foodhub.fulfilment.enums.FulfilmentType;
import com.foodhub.fulfilment.event.OrderCreatedEventPayload;
import com.foodhub.fulfilment.service.FulfilmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.Mockito.*;

class OrderCreatedConsumerTest {

    private FulfilmentService fulfilmentService;
    private OrderCreatedConsumer consumer;
    private final UUID orderId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        fulfilmentService = mock(FulfilmentService.class);
        consumer = new OrderCreatedConsumer(fulfilmentService);
    }

    @Test
    void deliveryOrderIsRecorded() {
        consumer.onOrderCreated(new OrderCreatedEventPayload(orderId, "DELIVERY", "5 Lake Rd"));

        verify(fulfilmentService).recordOrderDetails(orderId, FulfilmentType.DELIVERY, "5 Lake Rd");
    }

    @Test
    void collectionOrderIsRecorded() {
        consumer.onOrderCreated(new OrderCreatedEventPayload(orderId, "collection", null));

        verify(fulfilmentService).recordOrderDetails(orderId, FulfilmentType.COLLECTION, null);
    }

    @Test
    void invalidEventsAreSkipped() {
        consumer.onOrderCreated(null);
        consumer.onOrderCreated(new OrderCreatedEventPayload(null, "DELIVERY", "x"));
        consumer.onOrderCreated(new OrderCreatedEventPayload(orderId, "DRONE", "x"));
        consumer.onOrderCreated(new OrderCreatedEventPayload(orderId, null, "x"));
        consumer.onOrderCreated(new OrderCreatedEventPayload(orderId, "DELIVERY", "a".repeat(256)));

        verifyNoInteractions(fulfilmentService);
    }
}
