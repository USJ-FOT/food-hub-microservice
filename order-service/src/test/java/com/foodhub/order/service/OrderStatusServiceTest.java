package com.foodhub.order.service;

import com.foodhub.order.dto.OrderResponse;
import com.foodhub.order.dto.OrderStatusResponse;
import com.foodhub.order.dto.OrderStatusUpdateRequest;
import com.foodhub.order.entity.CustomerOrder;
import com.foodhub.order.entity.OrderItem;
import com.foodhub.order.enums.FulfillmentType;
import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.event.OrderConfirmedEvent;
import com.foodhub.order.exception.InvalidOrderException;
import com.foodhub.order.exception.ResourceNotFoundException;
import com.foodhub.order.mapper.OrderMapper;
import com.foodhub.order.producer.OrderEventProducer;
import com.foodhub.order.repository.OrderRepository;
import com.foodhub.order.service.impl.OrderStatusServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderStatusServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Spy
    private OrderMapper orderMapper = new OrderMapper();

    @Mock
    private OrderEventProducer orderEventProducer;

    @InjectMocks
    private OrderStatusServiceImpl orderStatusService;

    private final UUID deliveryOrderId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID collectionOrderId = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private CustomerOrder deliveryOrder;
    private CustomerOrder collectionOrder;

    @BeforeEach
    void setUp() {
        deliveryOrder = new CustomerOrder();
        deliveryOrder.setId(deliveryOrderId);
        deliveryOrder.setOrderNumber("ORD-DELIVERY-1");
        deliveryOrder.setFulfillmentType(FulfillmentType.DELIVERY);
        deliveryOrder.setOrderStatus(OrderStatus.PENDING);
        deliveryOrder.setCreatedAt(LocalDateTime.now());
        deliveryOrder.setUpdatedAt(LocalDateTime.now());

        collectionOrder = new CustomerOrder();
        collectionOrder.setId(collectionOrderId);
        collectionOrder.setOrderNumber("ORD-COLLECTION-1");
        collectionOrder.setFulfillmentType(FulfillmentType.COLLECTION);
        collectionOrder.setOrderStatus(OrderStatus.PENDING);
        collectionOrder.setCreatedAt(LocalDateTime.now());
        collectionOrder.setUpdatedAt(LocalDateTime.now());
    }

    @Test
    @DisplayName("Valid transition: PENDING -> CONFIRMED")
    void testTransition_PendingToConfirmed() {
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));
        when(orderRepository.save(deliveryOrder)).thenReturn(deliveryOrder);

        OrderStatusResponse response = orderStatusService.updateOrderStatus(
                deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.CONFIRMED));

        assertNotNull(response);
        assertEquals(OrderStatus.CONFIRMED, response.getOrderStatus());
    }

    @Test
    @DisplayName("Valid transition: PENDING -> REJECTED")
    void testTransition_PendingToRejected() {
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));
        when(orderRepository.save(deliveryOrder)).thenReturn(deliveryOrder);

        OrderStatusResponse response = orderStatusService.updateOrderStatus(
                deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.REJECTED));

        assertEquals(OrderStatus.REJECTED, response.getOrderStatus());
    }

    @Test
    @DisplayName("CONFIRMED publishes order.confirmed with items and schedule for the kitchen")
    void testConfirmPublishesOrderConfirmedEvent() {
        LocalDateTime scheduledFor = LocalDateTime.of(2026, 12, 24, 18, 30);
        deliveryOrder.setSpecialInstructions("No nuts");
        deliveryOrder.setScheduledOrder(true);
        deliveryOrder.setScheduledFor(scheduledFor);
        deliveryOrder.addItem(new OrderItem(UUID.randomUUID(), "Chicken Kottu", new BigDecimal("1200.00"),
                2, "Extra spicy", new BigDecimal("2400.00")));
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));
        when(orderRepository.save(deliveryOrder)).thenReturn(deliveryOrder);

        orderStatusService.updateOrderStatus(deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.CONFIRMED));

        ArgumentCaptor<OrderConfirmedEvent> captor = ArgumentCaptor.forClass(OrderConfirmedEvent.class);
        verify(orderEventProducer).sendOrderConfirmedEvent(captor.capture());
        OrderConfirmedEvent event = captor.getValue();
        assertEquals(deliveryOrderId, event.getOrderId());
        assertEquals("No nuts", event.getSpecialInstructions());
        assertEquals(scheduledFor, event.getScheduledFor());
        assertEquals(1, event.getItems().size());
        assertEquals("Chicken Kottu", event.getItems().get(0).getMenuItemName());
        assertEquals(2, event.getItems().get(0).getQuantity());
        assertEquals("Extra spicy", event.getItems().get(0).getSpecialInstructions());
    }

    @Test
    @DisplayName("Statuses other than CONFIRMED do not publish order.confirmed")
    void testNonConfirmTransitionDoesNotPublishOrderConfirmedEvent() {
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));
        when(orderRepository.save(deliveryOrder)).thenReturn(deliveryOrder);

        orderStatusService.updateOrderStatus(deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.REJECTED));

        verify(orderEventProducer, never()).sendOrderConfirmedEvent(any());
    }

    @Test
    @DisplayName("Valid delivery workflow: CONFIRMED -> PREPARING -> READY -> OUT_FOR_DELIVERY -> DELIVERED")
    void testValidDeliveryWorkflow() {
        deliveryOrder.setOrderStatus(OrderStatus.CONFIRMED);
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));
        when(orderRepository.save(deliveryOrder)).thenReturn(deliveryOrder);

        // CONFIRMED -> PREPARING
        OrderResponse res1 = orderStatusService.updateStatus(deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.PREPARING));
        assertEquals(OrderStatus.PREPARING, res1.getOrderStatus());

        // PREPARING -> READY
        OrderResponse res2 = orderStatusService.updateStatus(deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.READY));
        assertEquals(OrderStatus.READY, res2.getOrderStatus());

        // READY -> OUT_FOR_DELIVERY
        OrderResponse res3 = orderStatusService.updateStatus(deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.OUT_FOR_DELIVERY));
        assertEquals(OrderStatus.OUT_FOR_DELIVERY, res3.getOrderStatus());

        // OUT_FOR_DELIVERY -> DELIVERED
        OrderResponse res4 = orderStatusService.updateStatus(deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.DELIVERED));
        assertEquals(OrderStatus.DELIVERED, res4.getOrderStatus());
    }

    @Test
    @DisplayName("Valid collection workflow: CONFIRMED -> PREPARING -> READY -> COLLECTED")
    void testValidCollectionWorkflow() {
        collectionOrder.setOrderStatus(OrderStatus.CONFIRMED);
        when(orderRepository.findById(collectionOrderId)).thenReturn(Optional.of(collectionOrder));
        when(orderRepository.save(collectionOrder)).thenReturn(collectionOrder);

        // CONFIRMED -> PREPARING
        OrderResponse res1 = orderStatusService.updateStatus(collectionOrderId, new OrderStatusUpdateRequest(OrderStatus.PREPARING));
        assertEquals(OrderStatus.PREPARING, res1.getOrderStatus());

        // PREPARING -> READY
        OrderResponse res2 = orderStatusService.updateStatus(collectionOrderId, new OrderStatusUpdateRequest(OrderStatus.READY));
        assertEquals(OrderStatus.READY, res2.getOrderStatus());

        // READY -> COLLECTED
        OrderResponse res3 = orderStatusService.updateStatus(collectionOrderId, new OrderStatusUpdateRequest(OrderStatus.COLLECTED));
        assertEquals(OrderStatus.COLLECTED, res3.getOrderStatus());
    }

    @Test
    @DisplayName("Invalid transition: DELIVERY order must not become COLLECTED")
    void testInvalidTransition_DeliveryToCollected() {
        deliveryOrder.setOrderStatus(OrderStatus.READY);
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));

        InvalidOrderException ex = assertThrows(InvalidOrderException.class, () ->
                orderStatusService.updateStatus(deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.COLLECTED)));

        assertTrue(ex.getMessage().contains("DELIVERY order must not become COLLECTED"));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Invalid transition: COLLECTION order must not become OUT_FOR_DELIVERY")
    void testInvalidTransition_CollectionToOutForDelivery() {
        collectionOrder.setOrderStatus(OrderStatus.READY);
        when(orderRepository.findById(collectionOrderId)).thenReturn(Optional.of(collectionOrder));

        InvalidOrderException ex = assertThrows(InvalidOrderException.class, () ->
                orderStatusService.updateStatus(collectionOrderId, new OrderStatusUpdateRequest(OrderStatus.OUT_FOR_DELIVERY)));

        assertTrue(ex.getMessage().contains("COLLECTION order must not become OUT_FOR_DELIVERY"));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Invalid transition: PENDING order must not directly become PREPARING")
    void testInvalidTransition_PendingToPreparing() {
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));

        assertThrows(InvalidOrderException.class, () ->
                orderStatusService.updateStatus(deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.PREPARING)));
    }

    @Test
    @DisplayName("Terminal states (DELIVERED, COLLECTED, REJECTED, CANCELLED) cannot transition")
    void testTerminalStateTransitions() {
        deliveryOrder.setOrderStatus(OrderStatus.DELIVERED);
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));

        assertThrows(InvalidOrderException.class, () ->
                orderStatusService.updateStatus(deliveryOrderId, new OrderStatusUpdateRequest(OrderStatus.CONFIRMED)));
    }

    @Test
    @DisplayName("Event sync advances status forward monotonically without publishing order.confirmed")
    void testSyncOrderStatusFromEvent_advancesForward() {
        deliveryOrder.setOrderStatus(OrderStatus.CONFIRMED);
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));
        when(orderRepository.save(deliveryOrder)).thenReturn(deliveryOrder);

        OrderResponse res = orderStatusService.syncOrderStatusFromEvent(
                deliveryOrderId, OrderStatus.PREPARING, "kitchen-service");

        assertEquals(OrderStatus.PREPARING, res.getOrderStatus());
        verify(orderRepository).save(deliveryOrder);
        verify(orderEventProducer, never()).sendOrderConfirmedEvent(any());
    }

    @Test
    @DisplayName("Event sync handles cross-topic out-of-order events idempotently")
    void testSyncOrderStatusFromEvent_handlesCrossTopicOutOfOrderRace() {
        deliveryOrder.setOrderStatus(OrderStatus.PREPARING);
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));
        when(orderRepository.save(deliveryOrder)).thenReturn(deliveryOrder);

        // Fulfilment OUT_FOR_DELIVERY arrives before Kitchen READY
        OrderResponse res1 = orderStatusService.syncOrderStatusFromEvent(
                deliveryOrderId, OrderStatus.OUT_FOR_DELIVERY, "fulfilment-service");
        assertEquals(OrderStatus.OUT_FOR_DELIVERY, res1.getOrderStatus());
        verify(orderRepository, times(1)).save(deliveryOrder);

        // Late Kitchen READY must be ignored without reverting OUT_FOR_DELIVERY
        OrderResponse res2 = orderStatusService.syncOrderStatusFromEvent(
                deliveryOrderId, OrderStatus.READY, "kitchen-service");
        assertEquals(OrderStatus.OUT_FOR_DELIVERY, res2.getOrderStatus());
        verify(orderRepository, times(1)).save(deliveryOrder);
    }

    @Test
    @DisplayName("Event sync never overwrites terminal states such as CANCELLED")
    void testSyncOrderStatusFromEvent_preservesTerminalState() {
        deliveryOrder.setOrderStatus(OrderStatus.CANCELLED);
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.of(deliveryOrder));

        OrderResponse res = orderStatusService.syncOrderStatusFromEvent(
                deliveryOrderId, OrderStatus.PREPARING, "kitchen-service");

        assertEquals(OrderStatus.CANCELLED, res.getOrderStatus());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Event sync rejects incompatible fulfilment type transitions")
    void testSyncOrderStatusFromEvent_rejectsIncompatibleFulfillmentType() {
        collectionOrder.setOrderStatus(OrderStatus.READY);
        when(orderRepository.findById(collectionOrderId)).thenReturn(Optional.of(collectionOrder));

        assertThrows(InvalidOrderException.class, () ->
                orderStatusService.syncOrderStatusFromEvent(
                        collectionOrderId, OrderStatus.OUT_FOR_DELIVERY, "fulfilment-service"));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Event sync throws ResourceNotFoundException when order is missing")
    void testSyncOrderStatusFromEvent_missingOrder() {
        when(orderRepository.findById(deliveryOrderId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                orderStatusService.syncOrderStatusFromEvent(
                        deliveryOrderId, OrderStatus.READY, "kitchen-service"));
    }
}
