package com.foodhub.fulfilment.consumer;

import com.foodhub.fulfilment.dto.FulfilmentRequest;
import com.foodhub.fulfilment.event.KitchenTicketStatusEventPayload;
import com.foodhub.fulfilment.exception.DuplicateResourceException;
import com.foodhub.fulfilment.service.FulfilmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class KitchenTicketStatusConsumerTest {

    private FulfilmentService fulfilmentService;
    private KitchenTicketStatusConsumer consumer;
    private final UUID orderId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        fulfilmentService = mock(FulfilmentService.class);
        consumer = new KitchenTicketStatusConsumer(fulfilmentService);
    }

    @Test
    void createsFulfilmentRecordWhenKitchenMarksTicketReady() {
        KitchenTicketStatusEventPayload payload = new KitchenTicketStatusEventPayload(
                UUID.randomUUID(), UUID.randomUUID(), orderId, "PREPARING", "READY", LocalDateTime.now());

        consumer.onKitchenTicketStatusChanged(payload);

        verify(fulfilmentService).createFulfilment(argThat((FulfilmentRequest req) ->
                orderId.equals(req.getOrderId()) && req.getType() == null && req.getDeliveryAddress() == null));
    }

    @Test
    void ignoresDuplicateCreationWhenRestAlreadyCreatedFulfilment() {
        when(fulfilmentService.createFulfilment(any()))
                .thenThrow(new DuplicateResourceException("Already exists"));

        KitchenTicketStatusEventPayload payload = new KitchenTicketStatusEventPayload(
                UUID.randomUUID(), UUID.randomUUID(), orderId, "PREPARING", "READY", LocalDateTime.now());

        assertDoesNotThrow(() -> consumer.onKitchenTicketStatusChanged(payload));
    }

    @Test
    void ignoresNonReadyAndInvalidEvents() {
        consumer.onKitchenTicketStatusChanged(null);
        consumer.onKitchenTicketStatusChanged(new KitchenTicketStatusEventPayload(
                UUID.randomUUID(), UUID.randomUUID(), null, "PREPARING", "READY", LocalDateTime.now()));
        consumer.onKitchenTicketStatusChanged(new KitchenTicketStatusEventPayload(
                UUID.randomUUID(), UUID.randomUUID(), orderId, "RECEIVED", "PREPARING", LocalDateTime.now()));

        verifyNoInteractions(fulfilmentService);
    }
}
