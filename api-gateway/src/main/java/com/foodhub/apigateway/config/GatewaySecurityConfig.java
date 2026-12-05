package com.foodhub.apigateway.config;

import com.foodhub.apigateway.security.GatewayAccessDeniedHandler;
import com.foodhub.apigateway.security.GatewayAuthenticationEntryPoint;
import com.foodhub.apigateway.security.SupabaseJwtAuthenticationConverter;
import com.foodhub.apigateway.security.SupabaseReactiveJwtDecoder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;

import java.util.List;

@Configuration
@EnableWebFluxSecurity
public class GatewaySecurityConfig {

    private final JwtAuthProperties jwtAuthProperties;
    private final RbacPolicyProperties rbacPolicyProperties;
    private final SupabaseReactiveJwtDecoder jwtDecoder;
    private final SupabaseJwtAuthenticationConverter jwtAuthenticationConverter;
    private final GatewayAuthenticationEntryPoint authenticationEntryPoint;
    private final GatewayAccessDeniedHandler accessDeniedHandler;

    public GatewaySecurityConfig(
            JwtAuthProperties jwtAuthProperties,
            RbacPolicyProperties rbacPolicyProperties,
            SupabaseReactiveJwtDecoder jwtDecoder,
            SupabaseJwtAuthenticationConverter jwtAuthenticationConverter,
            GatewayAuthenticationEntryPoint authenticationEntryPoint,
            GatewayAccessDeniedHandler accessDeniedHandler
    ) {
        this.jwtAuthProperties = jwtAuthProperties;
        this.rbacPolicyProperties = rbacPolicyProperties;
        this.jwtDecoder = jwtDecoder;
        this.jwtAuthenticationConverter = jwtAuthenticationConverter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance());

        if (!jwtAuthProperties.isEnabled()) {
            return http
                    .authorizeExchange(exchanges -> exchanges.anyExchange().permitAll())
                    .build();
        }

        return http
                .authorizeExchange(exchanges -> {
                    exchanges.pathMatchers(HttpMethod.OPTIONS, "/**").permitAll();
                    applyRbacRules(exchanges, rbacPolicyProperties.getRules());
                    exchanges.anyExchange().authenticated();
                })
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .jwt(jwt -> jwt
                                .jwtDecoder(jwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter)
                        )
                )
                .build();
    }

    private void applyRbacRules(
            ServerHttpSecurity.AuthorizeExchangeSpec exchanges,
            List<RbacPolicyProperties.RbacRule> rules
    ) {
        if (rules == null) {
            return;
        }
        for (RbacPolicyProperties.RbacRule rule : rules) {
            if (rule.getPaths() == null || rule.getPaths().isEmpty()) {
                continue;
            }
            String[] paths = rule.getPaths().toArray(String[]::new);
            List<String> methods = rule.getMethods();

            if (methods == null || methods.isEmpty()) {
                applyAuthorizationAction(exchanges.pathMatchers(paths), rule);
            } else {
                for (String method : methods) {
                    HttpMethod httpMethod = HttpMethod.valueOf(method.trim().toUpperCase());
                    applyAuthorizationAction(exchanges.pathMatchers(httpMethod, paths), rule);
                }
            }
        }
    }

    private void applyAuthorizationAction(
            ServerHttpSecurity.AuthorizeExchangeSpec.Access access,
            RbacPolicyProperties.RbacRule rule
    ) {
        if (rule.isDenyAll()) {
            access.denyAll();
        } else if (rule.isPermitAll()) {
            access.permitAll();
        } else if (rule.getRoles() != null && !rule.getRoles().isEmpty()) {
            access.hasAnyRole(rule.getRoles().toArray(String[]::new));
        } else {
            access.authenticated();
        }
    }
}
