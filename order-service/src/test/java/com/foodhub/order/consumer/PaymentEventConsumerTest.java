package com.foodhub.order.consumer;

import com.foodhub.order.dto.PaymentStatusUpdateRequest;
import com.foodhub.order.enums.PaymentStatus;
import com.foodhub.order.event.MenuItemEventPayload;
import com.foodhub.order.event.PaymentEventPayload;
import com.foodhub.order.exception.ResourceNotFoundException;
import com.foodhub.order.service.OrderService;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentEventConsumerTest {

    @Mock
    private OrderService orderService;

    @InjectMocks
    private PaymentEventConsumer paymentEventConsumer;

    @Test
    void consumePaymentEvent_updatesOrderToPaidOnPaymentSucceeded() {
        UUID orderId = UUID.randomUUID();
        PaymentEventPayload payload = new PaymentEventPayload();
        payload.setEventType("PaymentSucceededEvent");
        payload.setOrderId(orderId);
        payload.setPaymentId(UUID.randomUUID());
        payload.setPaymentStatus("SUCCEEDED");

        paymentEventConsumer.consumePaymentEvent(payload);

        ArgumentCaptor<PaymentStatusUpdateRequest> captor = ArgumentCaptor.forClass(PaymentStatusUpdateRequest.class);
        verify(orderService).updatePaymentStatus(eq(orderId), captor.capture());
        assertEquals(PaymentStatus.PAID, captor.getValue().getPaymentStatus());
    }

    @Test
    void consumePaymentEvent_updatesOrderToFailedOnPaymentFailed() {
        UUID orderId = UUID.randomUUID();
        PaymentEventPayload payload = new PaymentEventPayload();
        payload.setEventType("PaymentFailedEvent");
        payload.setOrderId(orderId);
        payload.setPaymentStatus("FAILED");

        paymentEventConsumer.consumePaymentEvent(payload);

        ArgumentCaptor<PaymentStatusUpdateRequest> captor = ArgumentCaptor.forClass(PaymentStatusUpdateRequest.class);
        verify(orderService).updatePaymentStatus(eq(orderId), captor.capture());
        assertEquals(PaymentStatus.FAILED, captor.getValue().getPaymentStatus());
    }

    @Test
    void consumePaymentEvent_updatesOrderToRefundedOnlyOnFullRefund() {
        UUID orderId = UUID.randomUUID();
        PaymentEventPayload fullRefund = new PaymentEventPayload();
        fullRefund.setEventType("PaymentRefundedEvent");
        fullRefund.setOrderId(orderId);
        fullRefund.setPaymentStatus("REFUNDED");

        paymentEventConsumer.consumePaymentEvent(fullRefund);

        ArgumentCaptor<PaymentStatusUpdateRequest> captor = ArgumentCaptor.forClass(PaymentStatusUpdateRequest.class);
        verify(orderService).updatePaymentStatus(eq(orderId), captor.capture());
        assertEquals(PaymentStatus.REFUNDED, captor.getValue().getPaymentStatus());

        reset(orderService);

        PaymentEventPayload partialRefund = new PaymentEventPayload();
        partialRefund.setEventType("PaymentRefundedEvent");
        partialRefund.setOrderId(orderId);
        partialRefund.setPaymentStatus("PARTIALLY_REFUNDED");

        paymentEventConsumer.consumePaymentEvent(partialRefund);

        verifyNoInteractions(orderService);
    }

    @Test
    void consumePaymentEvent_handlesUnknownOrderWithoutThrowing() {
        UUID orderId = UUID.randomUUID();
        PaymentEventPayload payload = new PaymentEventPayload();
        payload.setEventType("PaymentSucceededEvent");
        payload.setOrderId(orderId);
        payload.setPaymentStatus("SUCCEEDED");

        when(orderService.updatePaymentStatus(eq(orderId), any()))
                .thenThrow(new ResourceNotFoundException("Order not found"));

        assertDoesNotThrow(() -> paymentEventConsumer.consumePaymentEvent(payload));
    }

    @Test
    void crossServiceDeserialization_paymentAndMenuEventsDeserializeIgnoringTypeHeaders() {
        UUID orderId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        String paymentJson = """
                {
                  "eventId": "%s",
                  "eventType": "PaymentSucceededEvent",
                  "paymentId": "%s",
                  "orderId": "%s",
                  "amount": 2650.00,
                  "currency": "LKR",
                  "paymentStatus": "SUCCEEDED",
                  "occurredAt": "2026-12-02T21:15:00"
                }
                """.formatted(UUID.randomUUID(), paymentId, orderId);

        var paymentDeserializer = new JacksonJsonDeserializer<PaymentEventPayload>();
        paymentDeserializer.configure(Map.of(
                JacksonJsonDeserializer.USE_TYPE_INFO_HEADERS, false,
                JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, PaymentEventPayload.class.getName(),
                JacksonJsonDeserializer.TRUSTED_PACKAGES, "*"
        ), false);

        var paymentHeaders = new RecordHeaders()
                .add("__TypeId__", "com.foodhub.payment.event.PaymentEvent".getBytes(StandardCharsets.UTF_8));

        PaymentEventPayload decodedPayment = paymentDeserializer.deserialize("payment.succeeded", paymentHeaders,
                paymentJson.getBytes(StandardCharsets.UTF_8));

        assertNotNull(decodedPayment);
        assertEquals(orderId, decodedPayment.getOrderId());
        assertEquals("PaymentSucceededEvent", decodedPayment.getEventType());
        assertEquals(new BigDecimal("2650.00"), decodedPayment.getAmount());

        UUID menuItemId = UUID.randomUUID();
        String menuJson = """
                {
                  "eventId": "evt-menu-1",
                  "eventType": "MENU_ITEM_CREATED",
                  "eventVersion": 1,
                  "menuItemId": "%s",
                  "name": "Chicken Kottu",
                  "price": 1200.00,
                  "category": "Kottu",
                  "available": true,
                  "occurredAt": "2026-12-02T21:15:00"
                }
                """.formatted(menuItemId);

        var menuDeserializer = new JacksonJsonDeserializer<MenuItemEventPayload>();
        menuDeserializer.configure(Map.of(
                JacksonJsonDeserializer.USE_TYPE_INFO_HEADERS, false,
                JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, MenuItemEventPayload.class.getName(),
                JacksonJsonDeserializer.TRUSTED_PACKAGES, "*"
        ), false);

        var menuHeaders = new RecordHeaders()
                .add("__TypeId__", "com.foodhub.menu.event.MenuItemEvent".getBytes(StandardCharsets.UTF_8));

        MenuItemEventPayload decodedMenu = menuDeserializer.deserialize("menu.item.created", menuHeaders,
                menuJson.getBytes(StandardCharsets.UTF_8));

        assertNotNull(decodedMenu);
        assertEquals(menuItemId, decodedMenu.getMenuItemId());
        assertEquals("Chicken Kottu", decodedMenu.getName());
        assertEquals(new BigDecimal("1200.00"), decodedMenu.getPrice());
    }
}
