package com.foodhub.order.service;

import com.foodhub.order.dto.OrderRequest;
import com.foodhub.order.dto.OrderResponse;
import com.foodhub.order.dto.PaymentStatusUpdateRequest;
import com.foodhub.order.enums.FulfillmentType;
import com.foodhub.order.enums.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface OrderService {

    OrderResponse createOrder(OrderRequest request);

    List<OrderResponse> getAllOrders();

    Page<OrderResponse> getAllOrdersPaged(Pageable pageable);

    OrderResponse getOrderById(UUID id);

    OrderResponse getOrderByOrderNumber(String orderNumber);

    List<OrderResponse> getOrdersByCustomerEmail(String email);

    List<OrderResponse> getOrdersByStatus(OrderStatus status);

    List<OrderResponse> getOrdersByFulfillmentType(FulfillmentType fulfillmentType);

    List<OrderResponse> getScheduledOrders();

    List<OrderResponse> searchOrders(String keyword);

    Page<OrderResponse> searchOrdersPaged(String keyword, Pageable pageable);

    OrderResponse cancelOrder(UUID id);

    OrderResponse updatePaymentStatus(UUID id, PaymentStatusUpdateRequest request);
}
