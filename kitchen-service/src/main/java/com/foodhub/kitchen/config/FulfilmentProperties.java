package com.foodhub.kitchen.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Settings for the Delivery & Fulfilment Service client (foodhub.fulfilment.*).
 * Validated at startup, so a bad value stops the app with a clear message.
 */
@Validated
@ConfigurationProperties(prefix = "foodhub.fulfilment")
public record FulfilmentProperties(
        @NotBlank
        @Pattern(regexp = "^https?://\\S+$", message = "must be an http(s) URL")
        String baseUrl,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout
) {
}
