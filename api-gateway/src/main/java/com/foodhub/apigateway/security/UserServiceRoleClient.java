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

    public boolean isConfigured() {
        return !normalizeBaseUrl(properties.getUserServiceUrl()).isBlank()
                && properties.getInternalApiKey() != null
                && !properties.getInternalApiKey().isBlank();
    }

    public Mono<Set<String>> fetchRoles(String supabaseUserId, String email) {
        return lookupAuthoritativeRoles(supabaseUserId, email, null)
                .map(RoleLookupResult::roles);
    }

    public Mono<RoleLookupResult> lookupAuthoritativeRoles(String supabaseUserId, String email, Instant jwtIssuedAt) {
        if (!isConfigured()) {
            return Mono.just(RoleLookupResult.notFound());
        }

        String cacheKey = buildCacheKey(supabaseUserId, email);
        if (cacheKey == null) {
            return Mono.just(RoleLookupResult.notFound());
        }

        CachedRoles cached = cache.get(cacheKey);
        if (cached != null
                && cached.expiresAt().isAfter(Instant.now())
                && (jwtIssuedAt == null || jwtIssuedAt.equals(cached.jwtIssuedAt()))) {
            return Mono.just(cached.result());
        }

        String baseUrl = normalizeBaseUrl(properties.getUserServiceUrl());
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
                .headers(headers -> headers.set(INTERNAL_KEY_HEADER, properties.getInternalApiKey()))
                .retrieve()
                .bodyToMono(UserRolesPayload.class)
                .timeout(Duration.ofSeconds(3))
                .map(payload -> {
                    if (payload.status() != null && !"ACTIVE".equalsIgnoreCase(payload.status())) {
                        RoleLookupResult inactive = RoleLookupResult.inactive();
                        cacheRoles(cacheKey, inactive, jwtIssuedAt);
                        return inactive;
                    }
                    Set<String> normalized = payload.roles() == null
                            ? Set.of()
                            : payload.roles().stream()
                                    .filter(r -> r != null && !r.isBlank())
                                    .map(r -> r.trim().toUpperCase(Locale.ROOT))
                                    .collect(Collectors.toUnmodifiableSet());
                    RoleLookupResult result = normalized.isEmpty()
                            ? RoleLookupResult.notFound()
                            : RoleLookupResult.found(normalized);
                    if (result.found()) {
                        cacheRoles(cacheKey, result, jwtIssuedAt);
                    }
                    return result;
                })
                .onErrorResume(ex -> {
                    log.debug("Role lookup from user-service unavailable/not found for [sub={}, email={}]: {}",
                            supabaseUserId, email, ex.getMessage());
                    return Mono.just(RoleLookupResult.notFound());
                });
    }

    private void cacheRoles(String key, RoleLookupResult result, Instant jwtIssuedAt) {
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.clear();
        }
        long ttl = Math.max(1, properties.getRoleCacheTtlSeconds());
        cache.put(key, new CachedRoles(result, jwtIssuedAt, Instant.now().plusSeconds(ttl)));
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

    public record RoleLookupResult(boolean found, boolean active, Set<String> roles) {
        public static RoleLookupResult found(Set<String> roles) {
            return new RoleLookupResult(true, true, roles);
        }

        public static RoleLookupResult inactive() {
            return new RoleLookupResult(true, false, Set.of());
        }

        public static RoleLookupResult notFound() {
            return new RoleLookupResult(false, true, Set.of());
        }
    }

    private record CachedRoles(RoleLookupResult result, Instant jwtIssuedAt, Instant expiresAt) {
    }

    private record UserRolesPayload(String userId, String supabaseUserId, String email, String status, Set<String> roles) {
    }
}
