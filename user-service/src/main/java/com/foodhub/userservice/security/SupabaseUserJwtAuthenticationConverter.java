package com.foodhub.userservice.security;

import com.foodhub.userservice.dto.role.UserRolesResponse;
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

        Set<String> resolvedRoles = userRoleService.resolveRolesByIdentity(subject, email)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .map(UserRolesResponse::getRoles)
                .orElse(Set.of());

        Collection<GrantedAuthority> authorities = resolvedRoles.stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        String principalName = subject != null ? subject : email;
        return new JwtAuthenticationToken(jwt, authorities, principalName);
    }
}
