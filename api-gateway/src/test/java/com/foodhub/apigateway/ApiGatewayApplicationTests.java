package com.foodhub.apigateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;

import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ApiGatewayApplicationTests {

    @Autowired
    private RouteLocator routeLocator;

    @Test
    void contextLoads() {
    }

    @Test
    void configuredRoutesIncludeAllServices() {
        Map<String, Route> routesById = routeLocator.getRoutes()
                .collectList()
                .block()
                .stream()
                .collect(Collectors.toMap(Route::getId, route -> route));

        assertThat(routesById).containsKeys("user-service", "menu-service", "order-service", "payment-service",
                "kitchen-service", "fulfilment-service");
        assertThat(routesById.get("user-service").getUri().toString()).isEqualTo("http://localhost:8081");
        assertThat(routesById.get("kitchen-service").getUri().toString()).isEqualTo("http://localhost:8086");
        assertThat(routesById.get("fulfilment-service").getUri().toString()).isEqualTo("http://localhost:8085");
        assertThat(routesById.get("menu-service").getUri().toString()).isEqualTo("http://localhost:8082");
        assertThat(routesById.get("order-service").getUri().toString()).isEqualTo("http://localhost:8083");
        assertThat(routesById.get("payment-service").getUri().toString()).isEqualTo("http://localhost:8084");
    }
}
