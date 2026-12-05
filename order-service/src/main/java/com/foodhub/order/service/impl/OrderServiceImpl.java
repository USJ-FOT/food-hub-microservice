package com.foodhub.order.service.impl;

import com.foodhub.order.dto.MenuItemResponse;
import com.foodhub.order.dto.OrderItemRequest;
import com.foodhub.order.dto.OrderRequest;
import com.foodhub.order.dto.OrderResponse;
import com.foodhub.order.dto.PaymentStatusUpdateRequest;
import com.foodhub.order.entity.CustomerOrder;
import com.foodhub.order.entity.OrderItem;
import com.foodhub.order.entity.OrderMenuItem;
import com.foodhub.order.enums.FulfillmentType;
import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.enums.PaymentStatus;
import com.foodhub.order.event.OrderCancelledEvent;
import com.foodhub.order.event.OrderCreatedEvent;
import com.foodhub.order.event.OrderItemEventDto;
import com.foodhub.order.exception.InvalidOrderException;
import com.foodhub.order.exception.ResourceNotFoundException;
import com.foodhub.order.mapper.OrderMapper;
import com.foodhub.order.producer.OrderEventProducer;
import com.foodhub.order.repository.OrderMenuItemRepository;
import com.foodhub.order.repository.OrderRepository;
import com.foodhub.order.service.OrderService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Service
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final OrderMenuItemRepository orderMenuItemRepository;
    private final OrderMapper orderMapper;
    private final OrderEventProducer orderEventProducer;

    @Value("${foodhub.order.delivery-fee:250.00}")
    private BigDecimal configuredDeliveryFee;

    public OrderServiceImpl(OrderRepository orderRepository,
                            OrderMenuItemRepository orderMenuItemRepository,
                            OrderMapper orderMapper,
                            OrderEventProducer orderEventProducer) {
        this.orderRepository = orderRepository;
        this.orderMenuItemRepository = orderMenuItemRepository;
        this.orderMapper = orderMapper;
        this.orderEventProducer = orderEventProducer;
    }

    @Override
    @Transactional
    public OrderResponse createOrder(OrderRequest request) {
        // 1. Validation of business rules
        validateOrderRequest(request);

        // 2. Fetch and validate each menu item snapshot from local projection
        CustomerOrder order = new CustomerOrder();
        order.setCustomerName(request.getCustomerName().trim());
        order.setCustomerEmail(request.getCustomerEmail().trim());
        order.setCustomerPhone(request.getCustomerPhone().trim());
        order.setFulfillmentType(request.getFulfillmentType());
        order.setDeliveryAddress(request.getDeliveryAddress() != null ? request.getDeliveryAddress().trim() : null);
        order.setSpecialInstructions(request.getSpecialInstructions() != null ? request.getSpecialInstructions().trim() : null);
        order.setPaymentMethod(request.getPaymentMethod());
        order.setOrderStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setScheduledOrder(Boolean.TRUE.equals(request.getScheduledOrder()));
        order.setScheduledFor(request.getScheduledFor());

        // Generate unique order number
        order.setOrderNumber(generateOrderNumber());

        BigDecimal subtotal = BigDecimal.ZERO;

        for (OrderItemRequest itemRequest : request.getItems()) {
            OrderMenuItem menuItem = orderMenuItemRepository.findById(itemRequest.getMenuItemId())
                    .orElseThrow(() -> new ResourceNotFoundException("Menu item with ID " + itemRequest.getMenuItemId() + " not found in local menu catalog"));

            if (Boolean.FALSE.equals(menuItem.getAvailable())) {
                throw new InvalidOrderException("Menu item '" + menuItem.getName() + "' (ID: " + menuItem.getId() + ") is currently unavailable");
            }

            BigDecimal unitPrice = menuItem.getPrice();
            BigDecimal quantity = BigDecimal.valueOf(itemRequest.getQuantity());
            BigDecimal lineTotal = unitPrice.multiply(quantity);

            OrderItem orderItem = new OrderItem();
            orderItem.setMenuItemId(menuItem.getId());
            orderItem.setMenuItemName(menuItem.getName());
            orderItem.setUnitPrice(unitPrice);
            orderItem.setQuantity(itemRequest.getQuantity());
            orderItem.setSpecialInstructions(itemRequest.getSpecialInstructions() != null ? itemRequest.getSpecialInstructions().trim() : null);
            orderItem.setLineTotal(lineTotal);

            order.addItem(orderItem);
            subtotal = subtotal.add(lineTotal);
        }

        // Delivery fee calculation
        BigDecimal deliveryFee = BigDecimal.ZERO;
        if (request.getFulfillmentType() == FulfillmentType.DELIVERY) {
            deliveryFee = configuredDeliveryFee != null ? configuredDeliveryFee : BigDecimal.valueOf(250.00);
        }

        BigDecimal totalAmount = subtotal.add(deliveryFee);

        order.setSubtotal(subtotal);
        order.setDeliveryFee(deliveryFee);
        order.setTotalAmount(totalAmount);

        CustomerOrder savedOrder = orderRepository.save(order);
        OrderResponse response = orderMapper.toOrderResponse(savedOrder);

        // Publish OrderCreatedEvent to Kafka
        publishOrderCreatedEvent(savedOrder);

        return response;
    }

    private void publishOrderCreatedEvent(CustomerOrder order) {
        try {
            List<OrderItemEventDto> itemDtos = order.getItems().stream()
                    .map(item -> new OrderItemEventDto(
                            item.getMenuItemId(),
                            item.getMenuItemName(),
                            item.getUnitPrice(),
                            item.getQuantity(),
                            item.getSpecialInstructions(),
                            item.getLineTotal()
                    ))
                    .toList();

            OrderCreatedEvent event = new OrderCreatedEvent(
                    order.getId(),
                    order.getOrderNumber(),
                    order.getCustomerName(),
                    order.getCustomerEmail(),
                    order.getCustomerPhone(),
                    order.getFulfillmentType() != null ? order.getFulfillmentType().name() : null,
                    order.getDeliveryAddress(),
                    order.getSpecialInstructions(),
                    order.getSubtotal(),
                    order.getDeliveryFee(),
                    order.getTotalAmount(),
                    order.getOrderStatus() != null ? order.getOrderStatus().name() : null,
                    order.getPaymentMethod() != null ? order.getPaymentMethod().name() : null,
                    order.getPaymentStatus() != null ? order.getPaymentStatus().name() : null,
                    order.getScheduledOrder(),
                    order.getScheduledFor(),
                    itemDtos
            );

            orderEventProducer.sendOrderCreatedEvent(event);
        } catch (Exception e) {
            // Event publication failures should not roll back the database transaction if fire-and-forget is intended,
            // or we log the critical warning.
            org.slf4j.LoggerFactory.getLogger(OrderServiceImpl.class)
                    .error("Failed to construct or dispatch OrderCreatedEvent for order {}: {}",
                            order.getOrderNumber(), e.getMessage(), e);
        }
    }

    private void validateOrderRequest(OrderRequest request) {
        if (request.getFulfillmentType() == FulfillmentType.DELIVERY) {
            if (request.getDeliveryAddress() == null || request.getDeliveryAddress().trim().isEmpty()) {
                throw new InvalidOrderException("Delivery address is required when fulfillment type is DELIVERY");
            }
        }

        if (Boolean.TRUE.equals(request.getScheduledOrder())) {
            if (request.getScheduledFor() == null) {
                throw new InvalidOrderException("Scheduled date and time is required when scheduledOrder is true");
            }
            if (!request.getScheduledFor().isAfter(LocalDateTime.now())) {
                throw new InvalidOrderException("Scheduled date and time must be in the future");
            }
        } else {
            if (request.getScheduledFor() != null) {
                throw new InvalidOrderException("Scheduled date and time must be null when scheduledOrder is false");
            }
        }

        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new InvalidOrderException("Order must contain at least one item");
        }

        for (OrderItemRequest item : request.getItems()) {
            if (item.getQuantity() == null || item.getQuantity() < 1) {
                throw new InvalidOrderException("Item quantity must be at least 1");
            }
        }
    }

    private String generateOrderNumber() {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String shortId = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "ORD-" + timestamp + "-" + shortId;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrders() {
        return orderMapper.toOrderResponseList(orderRepository.findAll());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OrderResponse> getAllOrdersPaged(Pageable pageable) {
        return orderRepository.findAll(pageable).map(orderMapper::toOrderResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getOrderById(UUID id) {
        CustomerOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));
        return orderMapper.toOrderResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getOrderByOrderNumber(String orderNumber) {
        CustomerOrder order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with order number: " + orderNumber));
        return orderMapper.toOrderResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersByCustomerEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            throw new InvalidOrderException("Customer email parameter is required");
        }
        return orderMapper.toOrderResponseList(
                orderRepository.findByCustomerEmailIgnoreCaseOrderByCreatedAtDesc(email.trim())
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersByStatus(OrderStatus status) {
        if (status == null) {
            throw new InvalidOrderException("Order status parameter is required");
        }
        return orderMapper.toOrderResponseList(orderRepository.findByOrderStatusOrderByCreatedAtDesc(status));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersByFulfillmentType(FulfillmentType fulfillmentType) {
        if (fulfillmentType == null) {
            throw new InvalidOrderException("Fulfillment type parameter is required");
        }
        return orderMapper.toOrderResponseList(orderRepository.findByFulfillmentTypeOrderByCreatedAtDesc(fulfillmentType));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getScheduledOrders() {
        return orderMapper.toOrderResponseList(orderRepository.findByScheduledOrderTrueOrderByScheduledForAsc());
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> searchOrders(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return getAllOrders();
        }
        return orderMapper.toOrderResponseList(orderRepository.searchOrders(keyword.trim()));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OrderResponse> searchOrdersPaged(String keyword, Pageable pageable) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return getAllOrdersPaged(pageable);
        }
        return orderRepository.searchOrdersPaged(keyword.trim(), pageable).map(orderMapper::toOrderResponse);
    }

    @Override
    @Transactional
    public OrderResponse cancelOrder(UUID id) {
        CustomerOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));

        // Cancellation is only allowed when order is PENDING or CONFIRMED
        if (order.getOrderStatus() != OrderStatus.PENDING && order.getOrderStatus() != OrderStatus.CONFIRMED) {
            throw new InvalidOrderException("Cannot cancel order in status '" + order.getOrderStatus() +
                    "'. Orders can only be cancelled while PENDING or CONFIRMED.");
        }

        order.setOrderStatus(OrderStatus.CANCELLED);
        CustomerOrder updatedOrder = orderRepository.save(order);
        OrderResponse response = orderMapper.toOrderResponse(updatedOrder);

        // Publish OrderCancelledEvent to Kafka
        try {
            OrderCancelledEvent event = new OrderCancelledEvent(
                    updatedOrder.getId(),
                    updatedOrder.getOrderNumber(),
                    "Cancelled by user or administrator"
            );
            orderEventProducer.sendOrderCancelledEvent(event);
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(OrderServiceImpl.class)
                    .error("Failed to publish OrderCancelledEvent for order {}: {}",
                            updatedOrder.getOrderNumber(), e.getMessage(), e);
        }

        return response;
    }

    @Override
    @Transactional
    public OrderResponse updatePaymentStatus(UUID id, PaymentStatusUpdateRequest request) {
        if (request == null || request.getPaymentStatus() == null) {
            throw new InvalidOrderException("Payment status is required");
        }

        CustomerOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));

        PaymentStatus current = order.getPaymentStatus();
        PaymentStatus target = request.getPaymentStatus();

        if (current == target) {
            return orderMapper.toOrderResponse(order);
        }
        if (current == PaymentStatus.REFUNDED) {
            return orderMapper.toOrderResponse(order);
        }
        if (current == PaymentStatus.PAID && (target == PaymentStatus.FAILED || target == PaymentStatus.PENDING)) {
            return orderMapper.toOrderResponse(order);
        }

        order.setPaymentStatus(target);
        CustomerOrder updatedOrder = orderRepository.save(order);
        return orderMapper.toOrderResponse(updatedOrder);
    }
}
