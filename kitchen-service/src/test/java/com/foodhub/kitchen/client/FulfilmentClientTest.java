package com.foodhub.kitchen.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class FulfilmentClientTest {

    private static final String BASE_URL = "http://fulfilment.test";
    private static final UUID ORDER_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID TICKET_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private MockRestServiceServer server;
    private FulfilmentClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new FulfilmentClient(builder.build());
    }

    private FulfilmentOrderRequest request() {
        return new FulfilmentOrderRequest(ORDER_ID, TICKET_ID, LocalDateTime.of(2026, 12, 2, 12, 0));
    }

    @Test
    @DisplayName("Posts the ready order to /api/fulfilment/orders")
    void notify_success() {
        server.expect(requestTo(BASE_URL + "/api/fulfilment/orders"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", TICKET_ID.toString()))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.orderId").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$.kitchenTicketId").value(TICKET_ID.toString()))
                .andRespond(withStatus(HttpStatus.CREATED));

        assertThat(client.notifyOrderReady(request())).isTrue();
        server.verify();
    }

    @Test
    @DisplayName("A 5xx from fulfilment is logged, not thrown")
    void notify_serverError_returnsFalse() {
        server.expect(requestTo(BASE_URL + "/api/fulfilment/orders"))
                .andRespond(withServerError());

        assertThat(client.notifyOrderReady(request())).isFalse();
    }

    @Test
    @DisplayName("An unreachable fulfilment service is logged, not thrown")
    void notify_unreachable_returnsFalse() {
        server.expect(requestTo(BASE_URL + "/api/fulfilment/orders"))
                .andRespond(withException(new IOException("Connection refused")));

        assertThat(client.notifyOrderReady(request())).isFalse();
    }
}
