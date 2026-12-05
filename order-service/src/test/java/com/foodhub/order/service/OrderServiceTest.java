package com.foodhub.order.service;

import com.foodhub.order.dto.OrderItemRequest;
import com.foodhub.order.dto.OrderRequest;
import com.foodhub.order.dto.OrderResponse;
import com.foodhub.order.entity.CustomerOrder;
import com.foodhub.order.entity.OrderItem;
import com.foodhub.order.entity.OrderMenuItem;
import com.foodhub.order.enums.FulfillmentType;
import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.enums.PaymentMethod;
import com.foodhub.order.enums.PaymentStatus;
import com.foodhub.order.exception.InvalidOrderException;
import com.foodhub.order.exception.ResourceNotFoundException;
import com.foodhub.order.mapper.OrderMapper;
import com.foodhub.order.producer.OrderEventProducer;
import com.foodhub.order.repository.OrderMenuItemRepository;
import com.foodhub.order.repository.OrderRepository;
import com.foodhub.order.service.impl.OrderServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderMenuItemRepository orderMenuItemRepository;

    @Spy
    private OrderMapper orderMapper = new OrderMapper();

    @Mock
    private OrderEventProducer orderEventProducer;

    @InjectMocks
    private OrderServiceImpl orderService;

    private final UUID sampleOrderId = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private final UUID sampleItemId1 = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private final UUID sampleItemId2 = UUID.fromString("20000000-0000-0000-0000-000000000002");
    private final UUID notFoundId = UUID.fromString("99999999-9999-9999-9999-999999999999");

    private OrderRequest orderRequest;
    private OrderMenuItem projItem1;
    private OrderMenuItem projItem2;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(orderService, "configuredDeliveryFee", new BigDecimal("250.00"));

        projItem1 = new OrderMenuItem(sampleItemId1, "Chicken Burger", "Juicy burger",
                new BigDecimal("1200.00"), "Burgers", "url", true,
                1L, "evt-1", LocalDateTime.now());

        projItem2 = new OrderMenuItem(sampleItemId2, "French Fries", "Crispy fries",
                new BigDecimal("500.00"), "Sides", "url", true,
                1L, "evt-2", LocalDateTime.now());

        orderRequest = new OrderRequest();
        orderRequest.setCustomerName("John Silva");
        orderRequest.setCustomerEmail("john@example.com");
        orderRequest.setCustomerPhone("0771234567");
        orderRequest.setFulfillmentType(FulfillmentType.DELIVERY);
        orderRequest.setDeliveryAddress("No. 25, Main Street, Colombo");
        orderRequest.setSpecialInstructions("Please deliver carefully");
        orderRequest.setPaymentMethod(PaymentMethod.CASH);
        orderRequest.setScheduledOrder(false);

        List<OrderItemRequest> items = new ArrayList<>();
        items.add(new OrderItemRequest(sampleItemId1, 2, "Extra cheese"));
        orderRequest.setItems(items);
    }

    @Test
    @DisplayName("Successful order creation with single item and delivery fee using local projection")
    void testCreateOrder_Success() {
        when(orderMenuItemRepository.findById(sampleItemId1)).thenReturn(Optional.of(projItem1));
        when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(invocation -> {
            CustomerOrder o = invocation.getArgument(0);
            o.setId(sampleOrderId);
            return o;
        });

        OrderResponse response = orderService.createOrder(orderRequest);

        assertNotNull(response);
        assertEquals(sampleOrderId, response.getId());
        assertEquals("John Silva", response.getCustomerName());
        assertEquals(OrderStatus.PENDING, response.getOrderStatus());
        assertEquals(PaymentStatus.PENDING, response.getPaymentStatus());
        assertEquals(new BigDecimal("2400.00"), response.getSubtotal()); // 1200 * 2
        assertEquals(new BigDecimal("250.00"), response.getDeliveryFee());
        assertEquals(new BigDecimal("2650.00"), response.getTotalAmount());
        assertEquals(1, response.getItems().size());
        assertEquals("Chicken Burger", response.getItems().get(0).getMenuItemName());
        assertTrue(response.getOrderNumber().startsWith("ORD-"));
        verify(orderRepository, times(1)).save(any(CustomerOrder.class));
        verify(orderEventProducer, times(1)).sendOrderCreatedEvent(any());
    }

    @Test
    @DisplayName("Order creation with multiple items calculates correct subtotal and total from projection")
    void testCreateOrder_MultipleItems_Success() {
        orderRequest.getItems().add(new OrderItemRequest(sampleItemId2, 3, "Extra crispy"));

        when(orderMenuItemRepository.findById(sampleItemId1)).thenReturn(Optional.of(projItem1));
        when(orderMenuItemRepository.findById(sampleItemId2)).thenReturn(Optional.of(projItem2));
        when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(invocation -> {
            CustomerOrder o = invocation.getArgument(0);
            o.setId(sampleOrderId);
            return o;
        });

        OrderResponse response = orderService.createOrder(orderRequest);

        assertNotNull(response);
        // Subtotal: (1200 * 2) + (500 * 3) = 2400 + 1500 = 3900.00
        assertEquals(new BigDecimal("3900.00"), response.getSubtotal());
        assertEquals(new BigDecimal("250.00"), response.getDeliveryFee());
        assertEquals(new BigDecimal("4150.00"), response.getTotalAmount());
        assertEquals(2, response.getItems().size());
    }

    @Test
    @DisplayName("Collection order has zero delivery fee")
    void testCreateOrder_CollectionZeroDeliveryFee() {
        orderRequest.setFulfillmentType(FulfillmentType.COLLECTION);
        orderRequest.setDeliveryAddress(null);

        when(orderMenuItemRepository.findById(sampleItemId1)).thenReturn(Optional.of(projItem1));
        when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(invocation -> {
            CustomerOrder o = invocation.getArgument(0);
            o.setId(sampleOrderId);
            return o;
        });

        OrderResponse response = orderService.createOrder(orderRequest);

        assertNotNull(response);
        assertEquals(BigDecimal.ZERO, response.getDeliveryFee());
        assertEquals(new BigDecimal("2400.00"), response.getSubtotal());
        assertEquals(new BigDecimal("2400.00"), response.getTotalAmount());
    }

    @Test
    @DisplayName("Order creation fails when delivery address is missing for DELIVERY")
    void testCreateOrder_MissingDeliveryAddress_ThrowsException() {
        orderRequest.setFulfillmentType(FulfillmentType.DELIVERY);
        orderRequest.setDeliveryAddress("   ");

        assertThrows(InvalidOrderException.class, () -> orderService.createOrder(orderRequest));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Order creation with invalid/non-existing menu item throws ResourceNotFoundException")
    void testCreateOrder_InvalidMenuItem_ThrowsException() {
        when(orderMenuItemRepository.findById(sampleItemId1)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> orderService.createOrder(orderRequest));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Order creation with unavailable menu item throws InvalidOrderException")
    void testCreateOrder_UnavailableMenuItem_ThrowsException() {
        projItem1.setAvailable(false);
        when(orderMenuItemRepository.findById(sampleItemId1)).thenReturn(Optional.of(projItem1));

        InvalidOrderException ex = assertThrows(InvalidOrderException.class, () -> orderService.createOrder(orderRequest));
        assertTrue(ex.getMessage().contains("currently unavailable"));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Scheduled order validation fails if scheduledFor is in the past")
    void testCreateOrder_ScheduledOrderInPast_ThrowsException() {
        orderRequest.setScheduledOrder(true);
        orderRequest.setScheduledFor(LocalDateTime.now().minusHours(2));

        assertThrows(InvalidOrderException.class, () -> orderService.createOrder(orderRequest));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Scheduled order validation fails if scheduledFor is null when scheduledOrder is true")
    void testCreateOrder_ScheduledOrderNullDate_ThrowsException() {
        orderRequest.setScheduledOrder(true);
        orderRequest.setScheduledFor(null);

        assertThrows(InvalidOrderException.class, () -> orderService.createOrder(orderRequest));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Cancel order successfully when PENDING")
    void testCancelOrder_Success() {
        CustomerOrder order = new CustomerOrder();
        order.setId(sampleOrderId);
        order.setOrderNumber("ORD-CANCEL-1");
        order.setOrderStatus(OrderStatus.PENDING);

        when(orderRepository.findById(sampleOrderId)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OrderResponse response = orderService.cancelOrder(sampleOrderId);

        assertNotNull(response);
        assertEquals(OrderStatus.CANCELLED, response.getOrderStatus());
        verify(orderEventProducer, times(1)).sendOrderCancelledEvent(any());
    }

    @Test
    @DisplayName("Cancel order throws exception when order is already DELIVERED")
    void testCancelOrder_AlreadyDelivered_ThrowsException() {
        CustomerOrder order = new CustomerOrder();
        order.setId(sampleOrderId);
        order.setOrderNumber("ORD-CANCEL-2");
        order.setOrderStatus(OrderStatus.DELIVERED);

        when(orderRepository.findById(sampleOrderId)).thenReturn(Optional.of(order));

        assertThrows(InvalidOrderException.class, () -> orderService.cancelOrder(sampleOrderId));
        verify(orderEventProducer, never()).sendOrderCancelledEvent(any());
    }

    @Test
    @DisplayName("Retrieve order by ID successfully")
    void testGetOrderById_Success() {
        CustomerOrder order = new CustomerOrder();
        order.setId(sampleOrderId);
        order.setOrderNumber("ORD-12345");
        order.setCustomerName("Jane");
        order.setOrderStatus(OrderStatus.CONFIRMED);

        when(orderRepository.findById(sampleOrderId)).thenReturn(Optional.of(order));

        OrderResponse response = orderService.getOrderById(sampleOrderId);

        assertNotNull(response);
        assertEquals(sampleOrderId, response.getId());
        assertEquals("ORD-12345", response.getOrderNumber());
    }

    @Test
    @DisplayName("Retrieve order by ID when not found throws ResourceNotFoundException")
    void testGetOrderById_NotFound() {
        when(orderRepository.findById(notFoundId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> orderService.getOrderById(notFoundId));
    }

    @Test
    @DisplayName("Update payment status guards against invalid regressions from PAID or REFUNDED")
    void testUpdatePaymentStatus_GuardsAgainstRegression() {
        CustomerOrder order = new CustomerOrder();
        order.setId(sampleOrderId);
        order.setOrderNumber("ORD-PAY-1");
        order.setPaymentStatus(PaymentStatus.PAID);

        when(orderRepository.findById(sampleOrderId)).thenReturn(Optional.of(order));

        OrderResponse res = orderService.updatePaymentStatus(
                sampleOrderId,
                new com.foodhub.order.dto.PaymentStatusUpdateRequest(PaymentStatus.FAILED)
        );

        assertEquals(PaymentStatus.PAID, res.getPaymentStatus());
        verify(orderRepository, never()).save(any());
    }
}
