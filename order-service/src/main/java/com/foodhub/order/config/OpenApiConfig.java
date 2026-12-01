package com.foodhub.order.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI orderServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("FoodHub Order Service API")
                        .description("Microservice REST API for FoodHub Order Management, Status Workflow, and Menu Service Integration - ITS4243 Assignment")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("FoodHub Architecture Team")
                                .email("support@foodhub.com")));
    }
}
