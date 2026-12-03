package com.foodhub.kitchen.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Notifies the Delivery & Fulfilment Service that an order is ready.
 * Never throws: a failure is logged and the kitchen ticket stays READY.
 * No automatic retry, because the POST is not known to be idempotent on the
 * receiving side; an Idempotency-Key header is sent so it can deduplicate.
 */
@Component
public class FulfilmentClient {

    static final String ORDERS_PATH = "/api/fulfilment/orders";
    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private static final Logger log = LoggerFactory.getLogger(FulfilmentClient.class);

    private final RestClient restClient;

    public FulfilmentClient(@Qualifier("fulfilmentRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * @return true if the Fulfilment Service accepted the order, false otherwise
     */
    public boolean notifyOrderReady(FulfilmentOrderRequest request) {
        try {
            restClient.post()
                    .uri(ORDERS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(IDEMPOTENCY_HEADER, request.getKitchenTicketId().toString())
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Fulfilment notified: order {} ready (ticket {})",
                    request.getOrderId(), request.getKitchenTicketId());
            return true;
        } catch (RestClientResponseException ex) {
            log.warn("Fulfilment service rejected order {} (ticket {}) with HTTP {}; ticket stays READY",
                    request.getOrderId(), request.getKitchenTicketId(), ex.getStatusCode().value());
            return false;
        } catch (RestClientException ex) {
            log.warn("Fulfilment service unreachable for order {} (ticket {}): {}; ticket stays READY",
                    request.getOrderId(), request.getKitchenTicketId(), ex.getClass().getSimpleName());
            return false;
        }
    }
}
