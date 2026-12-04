package com.foodhub.apigateway.security;

import com.foodhub.apigateway.config.JwtAuthProperties;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Set;

@Service
public class RoleResolutionService {

    private final RoleClaimExtractor roleClaimExtractor;
    private final UserServiceRoleClient userServiceRoleClient;
    private final JwtAuthProperties properties;

    public RoleResolutionService(
            RoleClaimExtractor roleClaimExtractor,
            UserServiceRoleClient userServiceRoleClient,
            JwtAuthProperties properties
    ) {
        this.roleClaimExtractor = roleClaimExtractor;
        this.userServiceRoleClient = userServiceRoleClient;
        this.properties = properties;
    }

    public Mono<Set<String>> resolveRoles(Jwt jwt) {
        Set<String> tokenRoles = roleClaimExtractor.extractRoles(jwt);
        if (!tokenRoles.isEmpty()) {
            return Mono.just(tokenRoles);
        }
        if (!properties.isRoleFallbackEnabled()) {
            return Mono.just(Set.of());
        }
        String subject = jwt.getSubject();
        String email = jwt.getClaimAsString("email");
        return userServiceRoleClient.fetchRoles(subject, email);
    }
}
