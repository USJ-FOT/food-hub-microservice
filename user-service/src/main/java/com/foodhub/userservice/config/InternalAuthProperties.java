package com.foodhub.userservice.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "foodhub.security")
@Getter
@Setter
public class InternalAuthProperties {
    private String internalApiKey;
}
