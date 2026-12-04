package com.foodhub.apigateway.security;

import com.foodhub.apigateway.config.JwtAuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Component
public class UserServiceRoleClient {

    private static final Logger log = LoggerFactory.getLogger(UserServiceRoleClient.class);
    private static final String INTERNAL_KEY_HEADER = "X-Gateway-Internal-Key";
    private static final int MAX_CACHE_ENTRIES = 10_000;

    private final JwtAuthProperties properties;
    private final WebClient webClient;
    private final Map<String, CachedRoles> cache = new ConcurrentHashMap<>();

    public UserServiceRoleClient(JwtAuthProperties properties, ObjectProvider<WebClient.Builder> webClientBuilderProvider) {
        this.properties = properties;
        this.webClient = webClientBuilderProvider.getIfAvailable(WebClient::builder).build();
    }

    public Mono<Set<String>> fetchRoles(String supabaseUserId, String email) {
        String cacheKey = buildCacheKey(supabaseUserId, email);
        if (cacheKey == null) {
            return Mono.just(Set.of());
        }

        CachedRoles cached = cache.get(cacheKey);
        if (cached != null && cached.expiresAt().isAfter(Instant.now())) {
            return Mono.just(cached.roles());
        }

        String baseUrl = normalizeBaseUrl(properties.getUserServiceUrl());
        if (baseUrl.isBlank()) {
            return Mono.just(Set.of());
        }

        return webClient.get()
                .uri(baseUrl + "/api/users/internal/roles", uriBuilder -> {
                    if (supabaseUserId != null && !supabaseUserId.isBlank()) {
                        uriBuilder.queryParam("supabaseUserId", supabaseUserId);
                    }
                    if (email != null && !email.isBlank()) {
                        uriBuilder.queryParam("email", email);
                    }
                    return uriBuilder.build();
                })
                .headers(headers -> {
                    String apiKey = properties.getInternalApiKey();
                    if (apiKey != null && !apiKey.isBlank()) {
                        headers.set(INTERNAL_KEY_HEADER, apiKey);
                    }
                })
                .retrieve()
                .bodyToMono(UserRolesPayload.class)
                .timeout(Duration.ofSeconds(3))
                .map(payload -> {
                    if (payload.status() != null && !"ACTIVE".equalsIgnoreCase(payload.status())) {
                        return Set.<String>of();
                    }
                    Set<String> normalized = payload.roles() == null
                            ? Set.of()
                            : payload.roles().stream()
                                    .filter(r -> r != null && !r.isBlank())
                                    .map(r -> r.trim().toUpperCase(Locale.ROOT))
                                    .collect(Collectors.toUnmodifiableSet());
                    cacheRoles(cacheKey, normalized);
                    return normalized;
                })
                .onErrorResume(ex -> {
                    log.warn("Role lookup from user-service failed for [sub={}, email={}]: {}",
                            supabaseUserId, email, ex.getMessage());
                    return Mono.just(Set.of());
                });
    }

    private void cacheRoles(String key, Set<String> roles) {
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.clear();
        }
        long ttl = Math.max(1, properties.getRoleCacheTtlSeconds());
        cache.put(key, new CachedRoles(roles, Instant.now().plusSeconds(ttl)));
    }

    private String buildCacheKey(String supabaseUserId, String email) {
        if (supabaseUserId != null && !supabaseUserId.isBlank()) {
            return "sub:" + supabaseUserId.trim();
        }
        if (email != null && !email.isBlank()) {
            return "email:" + email.trim().toLowerCase(Locale.ROOT);
        }
        return null;
    }

    private String normalizeBaseUrl(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private record CachedRoles(Set<String> roles, Instant expiresAt) {
    }

    private record UserRolesPayload(String userId, String supabaseUserId, String email, String status, Set<String> roles) {
    }
}
