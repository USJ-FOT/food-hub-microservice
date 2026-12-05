package com.foodhub.kitchen.consumer;

import com.foodhub.kitchen.event.OrderCancelledEventPayload;
import com.foodhub.kitchen.service.KitchenTicketService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class OrderCancelledConsumerTest {

    @Mock
    private KitchenTicketService ticketService;

    @InjectMocks
    private OrderCancelledConsumer consumer;

    @Test
    void validOrderCancelled_cancelsTicket() {
        UUID orderId = UUID.randomUUID();
        OrderCancelledEventPayload payload = new OrderCancelledEventPayload();
        payload.setOrderId(orderId);
        payload.setOrderNumber("ORD-123");

        consumer.onOrderCancelled(payload);

        verify(ticketService).cancelTicketByOrderId(orderId);
    }

    @Test
    void missingOrderId_isSkipped() {
        consumer.onOrderCancelled(null);
        consumer.onOrderCancelled(new OrderCancelledEventPayload());

        verifyNoInteractions(ticketService);
    }
}
