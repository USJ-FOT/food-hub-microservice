package com.foodhub.menu.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI menuServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("FoodHub Menu Service API")
                        .description("Microservice REST API for FoodHub Menu Management, Categories, and Kafka Event Publishing - ITS4243 Assignment")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("FoodHub Architecture Team")
                                .email("support@foodhub.com")));
    }
}
