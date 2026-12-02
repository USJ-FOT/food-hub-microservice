package com.foodhub.payment.config;

import com.stripe.Stripe;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Slf4j
@Getter
@Configuration
public class StripeConfig {

    @Value("${stripe.secret-key:}")
    private String secretKey;

    @Value("${stripe.webhook-secret:}")
    private String webhookSecret;

    @Value("${stripe.default-currency:LKR}")
    private String defaultCurrency;

    @PostConstruct
    public void init() {
        if (StringUtils.hasText(secretKey)) {
            Stripe.apiKey = secretKey;
            log.info("Stripe SDK initialized successfully");
        } else {
            log.warn("Stripe secret key is not configured. Stripe API calls will fail until STRIPE_SECRET_KEY is set.");
        }
    }
}
