package com.foodhub.payment.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI paymentServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("FoodHub Payment Service API")
                        .description("REST API for payment processing, refunds, cancellations, and Stripe webhooks")
                        .version("1.0.0")
                        .contact(new Contact().name("FoodHub Engineering")));
    }
}
