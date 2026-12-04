package com.foodhub.apigateway.security;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Extracts trusted FoodHub RBAC roles from Supabase JWT claims.
 * Deliberately ignores user_metadata (end-user writable in Supabase) and Supabase's generic
 * "authenticated"/"anon" role claim, trusting only server-managed app_metadata or top-level roles.
 */
@Component
public class RoleClaimExtractor {

    private static final Set<String> IGNORED_SUPABASE_ROLES = Set.of("AUTHENTICATED", "ANON", "SERVICE_ROLE");

    public Set<String> extractRoles(Jwt jwt) {
        if (jwt == null) {
            return Set.of();
        }
        Set<String> roles = new LinkedHashSet<>();

        Object appMetadataObj = jwt.getClaim("app_metadata");
        if (appMetadataObj instanceof Map<?, ?> appMetadata) {
            collectRoles(appMetadata.get("roles"), roles);
            collectRoles(appMetadata.get("role"), roles);
        }

        collectRoles(jwt.getClaim("roles"), roles);
        return Set.copyOf(roles);
    }

    private void collectRoles(Object rawValue, Set<String> target) {
        if (rawValue == null) {
            return;
        }
        if (rawValue instanceof Collection<?> collection) {
            for (Object item : collection) {
                if (item != null) {
                    addNormalizedRole(item.toString(), target);
                }
            }
        } else if (rawValue instanceof String str) {
            for (String token : str.split(",")) {
                addNormalizedRole(token, target);
            }
        }
    }

    private void addNormalizedRole(String rawRole, Set<String> target) {
        if (rawRole == null || rawRole.isBlank()) {
            return;
        }
        String normalized = rawRole.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith("ROLE_")) {
            normalized = normalized.substring(5);
        }
        if (!normalized.isBlank() && !IGNORED_SUPABASE_ROLES.contains(normalized)) {
            target.add(normalized);
        }
    }
}
