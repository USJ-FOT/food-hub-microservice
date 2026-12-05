package com.foodhub.order.consumer;

import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.event.FulfilmentStatusEventPayload;
import com.foodhub.order.exception.InvalidOrderException;
import com.foodhub.order.exception.ResourceNotFoundException;
import com.foodhub.order.service.OrderStatusService;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FulfilmentEventConsumerTest {

    @Mock
    private OrderStatusService orderStatusService;

    @InjectMocks
    private FulfilmentEventConsumer fulfilmentEventConsumer;

    @Test
    void consumeFulfilmentStatusEvent_syncsOutForDeliveryDeliveredAndCollected() {
        UUID orderId = UUID.randomUUID();
        UUID fulfilmentId = UUID.randomUUID();

        fulfilmentEventConsumer.consumeFulfilmentStatusEvent(new FulfilmentStatusEventPayload(
                UUID.randomUUID(), fulfilmentId, orderId, "DELIVERY", "ASSIGNED", "OUT_FOR_DELIVERY", LocalDateTime.now()));
        fulfilmentEventConsumer.consumeFulfilmentStatusEvent(new FulfilmentStatusEventPayload(
                UUID.randomUUID(), fulfilmentId, orderId, "DELIVERY", "OUT_FOR_DELIVERY", "DELIVERED", LocalDateTime.now()));
        fulfilmentEventConsumer.consumeFulfilmentStatusEvent(new FulfilmentStatusEventPayload(
                UUID.randomUUID(), fulfilmentId, orderId, "COLLECTION", "AWAITING_COLLECTION", "COLLECTED", LocalDateTime.now()));

        verify(orderStatusService).syncOrderStatusFromEvent(orderId, OrderStatus.OUT_FOR_DELIVERY, "fulfilment-service");
        verify(orderStatusService).syncOrderStatusFromEvent(orderId, OrderStatus.DELIVERED, "fulfilment-service");
        verify(orderStatusService).syncOrderStatusFromEvent(orderId, OrderStatus.COLLECTED, "fulfilment-service");
    }

    @Test
    void consumeFulfilmentStatusEvent_ignoresUnsupportedStatusesAndInvalidPayloads() {
        UUID orderId = UUID.randomUUID();
        fulfilmentEventConsumer.consumeFulfilmentStatusEvent(null);
        fulfilmentEventConsumer.consumeFulfilmentStatusEvent(new FulfilmentStatusEventPayload(
                UUID.randomUUID(), UUID.randomUUID(), null, "DELIVERY", "ASSIGNED", "DELIVERED", LocalDateTime.now()));
        fulfilmentEventConsumer.consumeFulfilmentStatusEvent(new FulfilmentStatusEventPayload(
                UUID.randomUUID(), UUID.randomUUID(), orderId, "DELIVERY", "UNASSIGNED", "ASSIGNED", LocalDateTime.now()));

        verifyNoInteractions(orderStatusService);
    }

    @Test
    void consumeFulfilmentStatusEvent_handlesMissingOrInvalidOrderWithoutThrowing() {
        UUID orderId = UUID.randomUUID();
        when(orderStatusService.syncOrderStatusFromEvent(orderId, OrderStatus.DELIVERED, "fulfilment-service"))
                .thenThrow(new ResourceNotFoundException("Order not found"));

        assertDoesNotThrow(() -> fulfilmentEventConsumer.consumeFulfilmentStatusEvent(
                new FulfilmentStatusEventPayload(
                        UUID.randomUUID(), UUID.randomUUID(), orderId, "DELIVERY", "OUT_FOR_DELIVERY", "DELIVERED", LocalDateTime.now())));

        when(orderStatusService.syncOrderStatusFromEvent(orderId, OrderStatus.COLLECTED, "fulfilment-service"))
                .thenThrow(new InvalidOrderException("Invalid fulfilment type"));

        assertDoesNotThrow(() -> fulfilmentEventConsumer.consumeFulfilmentStatusEvent(
                new FulfilmentStatusEventPayload(
                        UUID.randomUUID(), UUID.randomUUID(), orderId, "COLLECTION", "AWAITING_COLLECTION", "COLLECTED", LocalDateTime.now())));
    }

    @Test
    void crossServiceDeserialization_ignoresFulfilmentTypeHeaders() {
        UUID eventId = UUID.randomUUID();
        UUID fulfilmentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        String json = """
                {
                  "eventId": "%s",
                  "fulfilmentId": "%s",
                  "orderId": "%s",
                  "fulfilmentType": "DELIVERY",
                  "previousStatus": "ASSIGNED",
                  "status": "OUT_FOR_DELIVERY",
                  "occurredAt": "2026-12-05T10:30:00"
                }
                """.formatted(eventId, fulfilmentId, orderId);

        var deserializer = new JacksonJsonDeserializer<FulfilmentStatusEventPayload>();
        deserializer.configure(Map.of(
                JacksonJsonDeserializer.USE_TYPE_INFO_HEADERS, false,
                JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, FulfilmentStatusEventPayload.class.getName(),
                JacksonJsonDeserializer.TRUSTED_PACKAGES, "*"
        ), false);

        var headers = new RecordHeaders()
                .add("__TypeId__", "com.foodhub.fulfilment.event.FulfilmentStatusEvent".getBytes(StandardCharsets.UTF_8));

        FulfilmentStatusEventPayload decoded = deserializer.deserialize(
                "fulfilment.status-changed", headers, json.getBytes(StandardCharsets.UTF_8));

        assertNotNull(decoded);
        assertEquals(orderId, decoded.getOrderId());
        assertEquals("DELIVERY", decoded.getFulfilmentType());
        assertEquals("OUT_FOR_DELIVERY", decoded.getStatus());
    }
}
