package com.foodhub.apigateway.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.stream.Collectors;

@Component
public class SupabaseJwtAuthenticationConverter implements Converter<Jwt, Mono<AbstractAuthenticationToken>> {

    private final RoleResolutionService roleResolutionService;

    public SupabaseJwtAuthenticationConverter(RoleResolutionService roleResolutionService) {
        this.roleResolutionService = roleResolutionService;
    }

    @Override
    public Mono<AbstractAuthenticationToken> convert(Jwt jwt) {
        return roleResolutionService.resolveRoles(jwt)
                .map(roles -> {
                    Collection<GrantedAuthority> authorities = roles.stream()
                            .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                            .collect(Collectors.toCollection(LinkedHashSet::new));
                    String principalName = jwt.getSubject() != null
                            ? jwt.getSubject()
                            : jwt.getClaimAsString("email");
                    return new JwtAuthenticationToken(jwt, authorities, principalName);
                });
    }
}
