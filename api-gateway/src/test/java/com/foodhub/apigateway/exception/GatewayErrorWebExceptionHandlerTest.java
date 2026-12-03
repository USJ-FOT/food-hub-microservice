package com.foodhub.apigateway.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.test.StepVerifier;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayErrorWebExceptionHandlerTest {

    private final GatewayErrorWebExceptionHandler handler = new GatewayErrorWebExceptionHandler();

    @Test
    void handleResponseStatusExceptionReturnsMatchingStatusAndEscapedJson() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/orders/123").build()
        );
        ResponseStatusException ex = new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Route \"missing\"\nline2");

        StepVerifier.create(handler.handle(exchange, ex)).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(exchange.getResponse().getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("\"status\":404");
        assertThat(body).contains("\"message\":\"Route \\\"missing\\\"\\nline2\"");
        assertThat(body).contains("\"path\":\"/api/orders/123\"");
    }

    @Test
    void handleNestedConnectExceptionReturnsServiceUnavailable() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/payments").build()
        );
        RuntimeException ex = new RuntimeException("Wrapper failure", new ConnectException("Connection refused: localhost/127.0.0.1:8084"));

        StepVerifier.create(handler.handle(exchange, ex)).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("\"status\":503");
        assertThat(body).contains("Target microservice is currently unavailable");
    }

    @Test
    void handleTimeoutExceptionReturnsGatewayTimeout() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/menu").build()
        );
        RuntimeException ex = new RuntimeException("Upstream timeout", new TimeoutException("Read timed out"));

        StepVerifier.create(handler.handle(exchange, ex)).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("\"status\":504");
        assertThat(body).contains("Target microservice timed out");
    }
}
