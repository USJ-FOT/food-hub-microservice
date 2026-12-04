package com.foodhub.apigateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.stream.Collectors;

/**
 * Strips untrusted identity headers from incoming client requests and forwards verified
 * identity context (X-User-Id, X-User-Email, X-User-Roles, X-Auth-Provider) downstream.
 */
@Component
public class UserContextHeaderFilter implements GlobalFilter, Ordered {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_EMAIL = "X-User-Email";
    public static final String HEADER_USER_ROLES = "X-User-Roles";
    public static final String HEADER_AUTH_PROVIDER = "X-Auth-Provider";
    public static final String HEADER_INTERNAL_KEY = "X-Gateway-Internal-Key";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(auth -> withVerifiedIdentityHeaders(exchange, auth))
                .defaultIfEmpty(stripUntrustedHeaders(exchange))
                .flatMap(chain::filter);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    private ServerWebExchange stripUntrustedHeaders(ServerWebExchange exchange) {
        ServerHttpRequest sanitized = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(HEADER_USER_ID);
                    headers.remove(HEADER_USER_EMAIL);
                    headers.remove(HEADER_USER_ROLES);
                    headers.remove(HEADER_AUTH_PROVIDER);
                    headers.remove(HEADER_INTERNAL_KEY);
                })
                .build();
        return exchange.mutate().request(sanitized).build();
    }

    private ServerWebExchange withVerifiedIdentityHeaders(ServerWebExchange exchange, JwtAuthenticationToken auth) {
        Jwt jwt = auth.getToken();
        String userId = jwt.getSubject();
        String email = jwt.getClaimAsString("email");
        String roles = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                .collect(Collectors.joining(","));

        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(HEADER_USER_ID);
                    headers.remove(HEADER_USER_EMAIL);
                    headers.remove(HEADER_USER_ROLES);
                    headers.remove(HEADER_AUTH_PROVIDER);
                    headers.remove(HEADER_INTERNAL_KEY);

                    if (userId != null && !userId.isBlank()) {
                        headers.set(HEADER_USER_ID, userId);
                    }
                    if (email != null && !email.isBlank()) {
                        headers.set(HEADER_USER_EMAIL, email);
                    }
                    if (!roles.isBlank()) {
                        headers.set(HEADER_USER_ROLES, roles);
                    }
                    headers.set(HEADER_AUTH_PROVIDER, "supabase");
                })
                .build();

        return exchange.mutate().request(mutated).build();
    }
}
