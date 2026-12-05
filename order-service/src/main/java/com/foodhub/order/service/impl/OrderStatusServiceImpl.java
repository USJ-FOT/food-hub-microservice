package com.foodhub.order.service.impl;

import com.foodhub.order.dto.OrderResponse;
import com.foodhub.order.dto.OrderStatusResponse;
import com.foodhub.order.dto.OrderStatusUpdateRequest;
import com.foodhub.order.entity.CustomerOrder;
import com.foodhub.order.enums.FulfillmentType;
import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.event.OrderConfirmedEvent;
import com.foodhub.order.event.OrderItemEventDto;
import com.foodhub.order.event.OrderStatusUpdatedEvent;
import com.foodhub.order.exception.InvalidOrderException;
import com.foodhub.order.exception.ResourceNotFoundException;
import com.foodhub.order.mapper.OrderMapper;
import com.foodhub.order.producer.OrderEventProducer;
import com.foodhub.order.repository.OrderRepository;
import com.foodhub.order.service.OrderStatusService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class OrderStatusServiceImpl implements OrderStatusService {

    private static final Logger log = LoggerFactory.getLogger(OrderStatusServiceImpl.class);

    private final OrderRepository orderRepository;
    private final OrderMapper orderMapper;
    private final OrderEventProducer orderEventProducer;

    public OrderStatusServiceImpl(OrderRepository orderRepository,
                                  OrderMapper orderMapper,
                                  OrderEventProducer orderEventProducer) {
        this.orderRepository = orderRepository;
        this.orderMapper = orderMapper;
        this.orderEventProducer = orderEventProducer;
    }

    @Override
    @Transactional
    public OrderStatusResponse updateOrderStatus(UUID orderId, OrderStatusUpdateRequest request) {
        OrderResponse orderResponse = updateStatus(orderId, request);
        return new OrderStatusResponse(
                orderResponse.getId(),
                orderResponse.getOrderNumber(),
                orderResponse.getOrderStatus(),
                orderResponse.getUpdatedAt(),
                "Order status successfully updated to " + orderResponse.getOrderStatus()
        );
    }

    @Override
    @Transactional
    public OrderResponse updateStatus(UUID orderId, OrderStatusUpdateRequest request) {
        if (request == null || request.getStatus() == null) {
            throw new InvalidOrderException("Order status is required");
        }

        CustomerOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + orderId));

        OrderStatus previousStatus = order.getOrderStatus();
        validateStatusTransition(order, request.getStatus());

        order.setOrderStatus(request.getStatus());
        CustomerOrder updatedOrder = orderRepository.save(order);
        OrderResponse response = orderMapper.toOrderResponse(updatedOrder);

        // Publish OrderStatusUpdatedEvent to Kafka
        try {
            OrderStatusUpdatedEvent event = new OrderStatusUpdatedEvent(
                    updatedOrder.getId(),
                    updatedOrder.getOrderNumber(),
                    previousStatus != null ? previousStatus.name() : null,
                    updatedOrder.getOrderStatus() != null ? updatedOrder.getOrderStatus().name() : null,
                    updatedOrder.getUpdatedAt() != null ? updatedOrder.getUpdatedAt() : LocalDateTime.now()
            );
            orderEventProducer.sendOrderStatusUpdatedEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish OrderStatusUpdatedEvent for order {}: {}",
                    updatedOrder.getOrderNumber(), e.getMessage(), e);
        }

        if (updatedOrder.getOrderStatus() == OrderStatus.CONFIRMED) {
            publishOrderConfirmedEvent(updatedOrder);
        }

        return response;
    }

    @Override
    @Transactional
    public OrderResponse syncOrderStatusFromEvent(UUID orderId, OrderStatus targetStatus, String source) {
        if (orderId == null || targetStatus == null) {
            throw new InvalidOrderException("Order ID and target status are required");
        }

        int targetRank = workflowRank(targetStatus);
        if (targetRank < 2) {
            throw new InvalidOrderException("Event status sync does not support target status: " + targetStatus);
        }

        CustomerOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + orderId));

        OrderStatus currentStatus = order.getOrderStatus();
        if (isTerminalState(currentStatus)) {
            log.info("Skipping {} sync to {} for order {} because current status {} is terminal",
                    source, targetStatus, orderId, currentStatus);
            return orderMapper.toOrderResponse(order);
        }

        validateFulfillmentCompatibility(order.getFulfillmentType(), targetStatus);

        int currentRank = workflowRank(currentStatus);
        if (currentRank >= targetRank) {
            log.info("Skipping {} sync to {} for order {} because current status {} (rank {}) is already at or ahead of target (rank {})",
                    source, targetStatus, orderId, currentStatus, currentRank, targetRank);
            return orderMapper.toOrderResponse(order);
        }

        order.setOrderStatus(targetStatus);
        CustomerOrder updatedOrder = orderRepository.save(order);
        log.info("Synchronized order {} ({}) status {} -> {} from {}",
                updatedOrder.getId(), updatedOrder.getOrderNumber(), currentStatus, targetStatus, source);

        try {
            OrderStatusUpdatedEvent event = new OrderStatusUpdatedEvent(
                    updatedOrder.getId(),
                    updatedOrder.getOrderNumber(),
                    currentStatus != null ? currentStatus.name() : null,
                    updatedOrder.getOrderStatus() != null ? updatedOrder.getOrderStatus().name() : null,
                    updatedOrder.getUpdatedAt() != null ? updatedOrder.getUpdatedAt() : LocalDateTime.now()
            );
            orderEventProducer.sendOrderStatusUpdatedEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish OrderStatusUpdatedEvent for order {}: {}",
                    updatedOrder.getOrderNumber(), e.getMessage(), e);
        }

        return orderMapper.toOrderResponse(updatedOrder);
    }

    /** Tells kitchen-service (via Kafka) that a confirmed order is ready to be prepared. */
    private void publishOrderConfirmedEvent(CustomerOrder order) {
        try {
            List<OrderItemEventDto> items = order.getItems().stream()
                    .map(item -> new OrderItemEventDto(
                            item.getMenuItemId(),
                            item.getMenuItemName(),
                            item.getUnitPrice(),
                            item.getQuantity(),
                            item.getSpecialInstructions(),
                            item.getLineTotal()
                    ))
                    .toList();

            orderEventProducer.sendOrderConfirmedEvent(new OrderConfirmedEvent(
                    order.getId(),
                    order.getOrderNumber(),
                    order.getFulfillmentType() != null ? order.getFulfillmentType().name() : null,
                    order.getSpecialInstructions(),
                    order.getScheduledOrder(),
                    order.getScheduledFor(),
                    items
            ));
        } catch (Exception e) {
            log.error("Failed to publish OrderConfirmedEvent for order {}: {}",
                    order.getOrderNumber(), e.getMessage(), e);
        }
    }

    /**
     * Validates business rules for status transitions:
     * PENDING -> CONFIRMED, REJECTED, CANCELLED
     * CONFIRMED -> PREPARING, CANCELLED
     * PREPARING -> READY
     * READY -> OUT_FOR_DELIVERY (DELIVERY only), COLLECTED (COLLECTION only)
     * OUT_FOR_DELIVERY -> DELIVERED
     * REJECTED, DELIVERED, COLLECTED, CANCELLED are terminal states.
     */
    public void validateStatusTransition(CustomerOrder order, OrderStatus targetStatus) {
        OrderStatus currentStatus = order.getOrderStatus();
        FulfillmentType fulfillmentType = order.getFulfillmentType();

        // Terminal states cannot transition to anything
        if (isTerminalState(currentStatus)) {
            throw new InvalidOrderException(
                    "Cannot change status of order with terminal status: " + currentStatus
            );
        }

        // Self-transition check
        if (currentStatus == targetStatus) {
            throw new InvalidOrderException(
                    "Order is already in status: " + targetStatus
            );
        }

        switch (currentStatus) {
            case PENDING:
                if (targetStatus == OrderStatus.CONFIRMED ||
                    targetStatus == OrderStatus.REJECTED ||
                    targetStatus == OrderStatus.CANCELLED) {
                    return;
                }
                break;

            case CONFIRMED:
                if (targetStatus == OrderStatus.PREPARING ||
                    targetStatus == OrderStatus.CANCELLED) {
                    return;
                }
                break;

            case PREPARING:
                if (targetStatus == OrderStatus.READY) {
                    return;
                }
                break;

            case READY:
                if (fulfillmentType == FulfillmentType.DELIVERY) {
                    if (targetStatus == OrderStatus.OUT_FOR_DELIVERY) {
                        return;
                    }
                    if (targetStatus == OrderStatus.COLLECTED) {
                        throw new InvalidOrderException(
                                "Invalid transition: A DELIVERY order must not become COLLECTED"
                        );
                    }
                } else if (fulfillmentType == FulfillmentType.COLLECTION) {
                    if (targetStatus == OrderStatus.COLLECTED) {
                        return;
                    }
                    if (targetStatus == OrderStatus.OUT_FOR_DELIVERY) {
                        throw new InvalidOrderException(
                                "Invalid transition: A COLLECTION order must not become OUT_FOR_DELIVERY"
                        );
                    }
                }
                break;

            case OUT_FOR_DELIVERY:
                if (targetStatus == OrderStatus.DELIVERED) {
                    return;
                }
                break;

            default:
                break;
        }

        throw new InvalidOrderException(
                "Invalid status transition from " + currentStatus + " to " + targetStatus +
                " for fulfillment type " + fulfillmentType
        );
    }

    private boolean isTerminalState(OrderStatus status) {
        return status == OrderStatus.REJECTED ||
               status == OrderStatus.DELIVERED ||
               status == OrderStatus.COLLECTED ||
               status == OrderStatus.CANCELLED;
    }

    private void validateFulfillmentCompatibility(FulfillmentType fulfillmentType, OrderStatus targetStatus) {
        if ((targetStatus == OrderStatus.OUT_FOR_DELIVERY || targetStatus == OrderStatus.DELIVERED)
                && fulfillmentType != FulfillmentType.DELIVERY) {
            throw new InvalidOrderException(
                    "Invalid status sync: " + targetStatus + " is only valid for DELIVERY orders (was " + fulfillmentType + ")"
            );
        }
        if (targetStatus == OrderStatus.COLLECTED && fulfillmentType != FulfillmentType.COLLECTION) {
            throw new InvalidOrderException(
                    "Invalid status sync: COLLECTED is only valid for COLLECTION orders (was " + fulfillmentType + ")"
            );
        }
    }

    private int workflowRank(OrderStatus status) {
        if (status == null) {
            return -1;
        }
        return switch (status) {
            case PENDING -> 0;
            case CONFIRMED -> 1;
            case PREPARING -> 2;
            case READY -> 3;
            case OUT_FOR_DELIVERY -> 4;
            case DELIVERED, COLLECTED -> 5;
            case REJECTED, CANCELLED -> -1;
        };
    }
}
