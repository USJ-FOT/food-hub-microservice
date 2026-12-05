package com.foodhub.order.service;

import com.foodhub.order.dto.OrderResponse;
import com.foodhub.order.dto.OrderStatusResponse;
import com.foodhub.order.dto.OrderStatusUpdateRequest;
import com.foodhub.order.enums.OrderStatus;

import java.util.UUID;

public interface OrderStatusService {

    OrderStatusResponse updateOrderStatus(UUID orderId, OrderStatusUpdateRequest request);

    OrderResponse updateStatus(UUID orderId, OrderStatusUpdateRequest request);

    OrderResponse syncOrderStatusFromEvent(UUID orderId, OrderStatus targetStatus, String source);
}
