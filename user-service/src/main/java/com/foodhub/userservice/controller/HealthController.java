package com.foodhub.userservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/health")
@Tag(name = "Health Controller", description = "Service health check endpoint")
public class HealthController {

    @GetMapping
    @Operation(summary = "Check user-service health", description = "Returns UP status and current timestamp")
    public Map<String, String> health() {
        return Map.of(
                "status", "UP",
                "service", "user-service",
                "timestamp", Instant.now().toString()
        );
    }
}
