package com.foodhub.apigateway.security;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Set;

@Service
public class RoleResolutionService {

    private final UserServiceRoleClient userServiceRoleClient;

    public RoleResolutionService(UserServiceRoleClient userServiceRoleClient) {
        this.userServiceRoleClient = userServiceRoleClient;
    }

    public Mono<Set<String>> resolveRoles(Jwt jwt) {
        if (jwt == null) {
            return Mono.just(Set.of());
        }
        String subject = jwt.getSubject();
        String email = jwt.getClaimAsString("email");
        return userServiceRoleClient.lookupAuthoritativeRoles(subject, email, jwt.getIssuedAt())
                .map(result -> result.active() ? result.roles() : Set.of());
    }
}
