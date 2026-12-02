package com.foodhub.payment.client;

import com.foodhub.payment.dto.response.OrderSummaryDto;
import com.foodhub.payment.exception.PaymentProcessingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.UUID;

@Slf4j
@Component
public class OrderServiceClient {

    private final RestClient restClient;

    @Autowired
    public OrderServiceClient(@Value("${foodhub.order-service.url:http://localhost:8083}") String orderServiceUrl) {
        this(buildRestClient(orderServiceUrl));
    }

    private static RestClient buildRestClient(String orderServiceUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder()
                .baseUrl(orderServiceUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public OrderServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public OrderSummaryDto getOrderById(UUID orderId) {
        try {
            OrderSummaryDto order = restClient.get()
                    .uri("/api/orders/{id}", orderId)
                    .retrieve()
                    .body(OrderSummaryDto.class);

            if (order == null || order.getId() == null) {
                throw new PaymentProcessingException("Invalid order response from Order Service for order: " + orderId,
                        HttpStatus.BAD_GATEWAY);
            }
            return order;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw new PaymentProcessingException("Order not found: " + orderId, HttpStatus.NOT_FOUND);
            }
            log.error("Order Service returned HTTP {} for order {}", ex.getStatusCode(), orderId);
            throw new PaymentProcessingException("Failed to verify order with Order Service", HttpStatus.BAD_GATEWAY, ex);
        } catch (RestClientException ex) {
            log.error("Unable to reach Order Service for order {}: {}", orderId, ex.getMessage());
            throw new PaymentProcessingException("Order Service is currently unavailable", HttpStatus.SERVICE_UNAVAILABLE, ex);
        }
    }
}
