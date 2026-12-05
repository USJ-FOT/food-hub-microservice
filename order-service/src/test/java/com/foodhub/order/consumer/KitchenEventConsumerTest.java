package com.foodhub.order.consumer;

import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.event.KitchenTicketStatusEventPayload;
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
class KitchenEventConsumerTest {

    @Mock
    private OrderStatusService orderStatusService;

    @InjectMocks
    private KitchenEventConsumer kitchenEventConsumer;

    @Test
    void consumeKitchenStatusEvent_syncsPreparingAndReady() {
        UUID orderId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();

        kitchenEventConsumer.consumeKitchenStatusEvent(new KitchenTicketStatusEventPayload(
                UUID.randomUUID(), ticketId, orderId, "RECEIVED", "PREPARING", LocalDateTime.now()));
        kitchenEventConsumer.consumeKitchenStatusEvent(new KitchenTicketStatusEventPayload(
                UUID.randomUUID(), ticketId, orderId, "PREPARING", "READY", LocalDateTime.now()));

        verify(orderStatusService).syncOrderStatusFromEvent(orderId, OrderStatus.PREPARING, "kitchen-service");
        verify(orderStatusService).syncOrderStatusFromEvent(orderId, OrderStatus.READY, "kitchen-service");
    }

    @Test
    void consumeKitchenStatusEvent_ignoresUnsupportedStatusesAndInvalidPayloads() {
        UUID orderId = UUID.randomUUID();
        kitchenEventConsumer.consumeKitchenStatusEvent(null);
        kitchenEventConsumer.consumeKitchenStatusEvent(new KitchenTicketStatusEventPayload(
                UUID.randomUUID(), UUID.randomUUID(), null, "RECEIVED", "PREPARING", LocalDateTime.now()));
        kitchenEventConsumer.consumeKitchenStatusEvent(new KitchenTicketStatusEventPayload(
                UUID.randomUUID(), UUID.randomUUID(), orderId, null, "RECEIVED", LocalDateTime.now()));
        kitchenEventConsumer.consumeKitchenStatusEvent(new KitchenTicketStatusEventPayload(
                UUID.randomUUID(), UUID.randomUUID(), orderId, "RECEIVED", "CANCELLED", LocalDateTime.now()));

        verifyNoInteractions(orderStatusService);
    }

    @Test
    void consumeKitchenStatusEvent_handlesMissingOrInvalidOrderWithoutThrowing() {
        UUID orderId = UUID.randomUUID();
        when(orderStatusService.syncOrderStatusFromEvent(orderId, OrderStatus.READY, "kitchen-service"))
                .thenThrow(new ResourceNotFoundException("Order not found"));

        assertDoesNotThrow(() -> kitchenEventConsumer.consumeKitchenStatusEvent(
                new KitchenTicketStatusEventPayload(
                        UUID.randomUUID(), UUID.randomUUID(), orderId, "PREPARING", "READY", LocalDateTime.now())));

        when(orderStatusService.syncOrderStatusFromEvent(orderId, OrderStatus.PREPARING, "kitchen-service"))
                .thenThrow(new InvalidOrderException("Invalid sync"));

        assertDoesNotThrow(() -> kitchenEventConsumer.consumeKitchenStatusEvent(
                new KitchenTicketStatusEventPayload(
                        UUID.randomUUID(), UUID.randomUUID(), orderId, "RECEIVED", "PREPARING", LocalDateTime.now())));
    }

    @Test
    void crossServiceDeserialization_ignoresKitchenTypeHeaders() {
        UUID eventId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        String json = """
                {
                  "eventId": "%s",
                  "ticketId": "%s",
                  "orderId": "%s",
                  "previousStatus": "PREPARING",
                  "status": "READY",
                  "occurredAt": "2026-12-05T10:15:00"
                }
                """.formatted(eventId, ticketId, orderId);

        var deserializer = new JacksonJsonDeserializer<KitchenTicketStatusEventPayload>();
        deserializer.configure(Map.of(
                JacksonJsonDeserializer.USE_TYPE_INFO_HEADERS, false,
                JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, KitchenTicketStatusEventPayload.class.getName(),
                JacksonJsonDeserializer.TRUSTED_PACKAGES, "*"
        ), false);

        var headers = new RecordHeaders()
                .add("__TypeId__", "com.foodhub.kitchen.event.KitchenTicketStatusEvent".getBytes(StandardCharsets.UTF_8));

        KitchenTicketStatusEventPayload decoded = deserializer.deserialize(
                "kitchen.ticket.status-changed", headers, json.getBytes(StandardCharsets.UTF_8));

        assertNotNull(decoded);
        assertEquals(orderId, decoded.getOrderId());
        assertEquals("READY", decoded.getStatus());
    }
}
