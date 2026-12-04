package com.foodhub.userservice.security;

import com.foodhub.userservice.dto.role.UserRolesResponse;
import com.foodhub.userservice.entity.RoleName;
import com.foodhub.userservice.entity.UserStatus;
import com.foodhub.userservice.service.UserRoleService;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class SupabaseUserJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRoleService userRoleService;

    public SupabaseUserJwtAuthenticationConverter(UserRoleService userRoleService) {
        this.userRoleService = userRoleService;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String subject = jwt.getSubject();
        String email = jwt.getClaimAsString("email");

        Set<String> resolvedRoles = resolveAuthoritativeRoles(jwt, subject, email);

        Collection<GrantedAuthority> authorities = resolvedRoles.stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        String principalName = subject != null ? subject : email;
        return new JwtAuthenticationToken(jwt, authorities, principalName);
    }

    private Set<String> resolveAuthoritativeRoles(Jwt jwt, String subject, String email) {
        Optional<UserRolesResponse> dbRoles = userRoleService.resolveRolesByIdentity(subject, email);
        if (dbRoles.isPresent()) {
            if (dbRoles.get().getStatus() != UserStatus.ACTIVE) {
                return Set.of();
            }
            if (!dbRoles.get().getRoles().isEmpty()) {
                return dbRoles.get().getRoles();
            }
        }
        return extractRolesFromAppMetadata(jwt);
    }

    private Set<String> extractRolesFromAppMetadata(Jwt jwt) {
        Set<String> roles = new LinkedHashSet<>();

        Object appMetadataObj = jwt.getClaim("app_metadata");
        if (appMetadataObj instanceof Map<?, ?> appMetadata) {
            collectRoles(appMetadata.get("roles"), roles);
            collectRoles(appMetadata.get("role"), roles);
        }

        collectRoles(jwt.getClaim("roles"), roles);
        return roles;
    }

    private void collectRoles(Object rawRoles, Set<String> target) {
        if (rawRoles == null) {
            return;
        }
        if (rawRoles instanceof Collection<?> collection) {
            for (Object item : collection) {
                addNormalizedRole(item != null ? item.toString() : null, target);
            }
        } else if (rawRoles instanceof String str) {
            for (String part : str.split(",")) {
                addNormalizedRole(part, target);
            }
        }
    }

    private void addNormalizedRole(String candidate, Set<String> target) {
        if (candidate == null || candidate.isBlank()) {
            return;
        }
        try {
            target.add(RoleName.fromString(candidate).name());
        } catch (IllegalArgumentException ignored) {
            // Ignore non-FoodHub role strings such as Supabase's "authenticated"
        }
    }
}
