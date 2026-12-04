package com.foodhub.apigateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RoleClaimExtractorTest {

    private final RoleClaimExtractor extractor = new RoleClaimExtractor();

    @Test
    void extractsRolesFromAppMetadataListAndIgnoresSupabaseBuiltinRoles() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject("user-1")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claim("role", "authenticated")
                .claim("app_metadata", Map.of("roles", List.of("customer", "ROLE_KITCHEN_STAFF", "authenticated")))
                .build();

        Set<String> roles = extractor.extractRoles(jwt);
        assertThat(roles).containsExactlyInAnyOrder("CUSTOMER", "KITCHEN_STAFF");
    }

    @Test
    void ignoresEndUserWritableUserMetadataRolesToPreventPrivilegeEscalation() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject("user-2")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claim("role", "authenticated")
                .claim("user_metadata", Map.of("roles", List.of("ADMIN")))
                .build();

        Set<String> roles = extractor.extractRoles(jwt);
        assertThat(roles).isEmpty();
    }
}
