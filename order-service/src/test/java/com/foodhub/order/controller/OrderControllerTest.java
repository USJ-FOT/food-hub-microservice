package com.foodhub.order.controller;

import com.foodhub.order.dto.OrderItemRequest;
import com.foodhub.order.dto.OrderRequest;
import com.foodhub.order.dto.OrderResponse;
import com.foodhub.order.dto.OrderStatusUpdateRequest;
import com.foodhub.order.dto.PaymentStatusUpdateRequest;
import com.foodhub.order.enums.FulfillmentType;
import com.foodhub.order.enums.OrderStatus;
import com.foodhub.order.enums.PaymentMethod;
import com.foodhub.order.enums.PaymentStatus;
import com.foodhub.order.service.OrderService;
import com.foodhub.order.service.OrderStatusService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {OrderController.class, OrderStatusController.class})
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private OrderStatusService orderStatusService;

    private final UUID sampleOrderId = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private final UUID sampleMenuItemId = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    @DisplayName("POST /api/orders returns 201 Created on valid order")
    void testCreateOrderEndpoint_Success() throws Exception {
        OrderRequest request = new OrderRequest();
        request.setCustomerName("Kamal Perera");
        request.setCustomerEmail("kamal@example.com");
        request.setCustomerPhone("0712345678");
        request.setFulfillmentType(FulfillmentType.DELIVERY);
        request.setDeliveryAddress("Colombo 07");
        request.setPaymentMethod(PaymentMethod.CASH);
        request.setScheduledOrder(false);
        request.setItems(List.of(new OrderItemRequest(sampleMenuItemId, 2, "Spicy")));

        OrderResponse response = new OrderResponse();
        response.setId(sampleOrderId);
        response.setOrderNumber("ORD-20261118-XYZ");
        response.setCustomerName("Kamal Perera");
        response.setOrderStatus(OrderStatus.PENDING);
        response.setTotalAmount(new BigDecimal("2650.00"));

        when(orderService.createOrder(any(OrderRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(sampleOrderId.toString()))
                .andExpect(jsonPath("$.orderNumber").value("ORD-20261118-XYZ"))
                .andExpect(jsonPath("$.orderStatus").value("PENDING"));
    }

    @Test
    @DisplayName("POST /api/orders returns 400 Bad Request on invalid payload")
    void testCreateOrderEndpoint_InvalidPayload() throws Exception {
        OrderRequest request = new OrderRequest();
        // Missing customer details and items

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/orders/{id} returns 200 OK")
    void testGetOrderByIdEndpoint_Success() throws Exception {
        OrderResponse response = new OrderResponse();
        response.setId(sampleOrderId);
        response.setOrderNumber("ORD-5555");
        response.setOrderStatus(OrderStatus.CONFIRMED);

        when(orderService.getOrderById(sampleOrderId)).thenReturn(response);

        mockMvc.perform(get("/api/orders/" + sampleOrderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sampleOrderId.toString()))
                .andExpect(jsonPath("$.orderNumber").value("ORD-5555"));
    }

    @Test
    @DisplayName("PATCH /api/orders/{id}/status returns 200 OK")
    void testUpdateOrderStatusEndpoint_Success() throws Exception {
        OrderStatusUpdateRequest updateRequest = new OrderStatusUpdateRequest(OrderStatus.CONFIRMED);

        OrderResponse response = new OrderResponse();
        response.setId(sampleOrderId);
        response.setOrderStatus(OrderStatus.CONFIRMED);

        when(orderStatusService.updateStatus(eq(sampleOrderId), any(OrderStatusUpdateRequest.class))).thenReturn(response);

        mockMvc.perform(patch("/api/orders/" + sampleOrderId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatus").value("CONFIRMED"));
    }

    @Test
    @DisplayName("PATCH /api/orders/{id}/cancel returns 200 OK")
    void testCancelOrderEndpoint_Success() throws Exception {
        OrderResponse response = new OrderResponse();
        response.setId(sampleOrderId);
        response.setOrderStatus(OrderStatus.CANCELLED);

        when(orderService.cancelOrder(sampleOrderId)).thenReturn(response);

        mockMvc.perform(patch("/api/orders/" + sampleOrderId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatus").value("CANCELLED"));
    }

    @Test
    @DisplayName("PATCH /api/orders/{id}/payment-status returns 200 OK")
    void testUpdatePaymentStatusEndpoint_Success() throws Exception {
        PaymentStatusUpdateRequest req = new PaymentStatusUpdateRequest(PaymentStatus.PAID);
        OrderResponse response = new OrderResponse();
        response.setId(sampleOrderId);
        response.setPaymentStatus(PaymentStatus.PAID);

        when(orderService.updatePaymentStatus(eq(sampleOrderId), any(PaymentStatusUpdateRequest.class))).thenReturn(response);

        mockMvc.perform(patch("/api/orders/" + sampleOrderId + "/payment-status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));
    }

    @Test
    @DisplayName("DELETE /api/orders returns 405 Method Not Allowed")
    void testUnsupportedMethod_Returns405() throws Exception {
        mockMvc.perform(delete("/api/orders"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }
}
