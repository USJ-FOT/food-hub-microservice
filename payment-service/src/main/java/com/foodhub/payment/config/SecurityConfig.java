package com.foodhub.payment.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Security configuration for the Payment Service.
 *
 * <p>Protects payment management endpoints when {@code foodhub.security.enabled=true}
 * using an API key / gateway-forwarded authentication header, while keeping
 * the Stripe webhook endpoint open to Stripe servers (verified via HMAC signature).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${foodhub.security.enabled:false}")
    private boolean securityEnabled;

    @Value("${foodhub.security.api-key:}")
    private String configuredApiKey;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(
                            "/api/v1/payments/webhook/stripe",
                            "/actuator/health",
                            "/actuator/info",
                            "/v3/api-docs/**",
                            "/swagger-ui/**",
                            "/swagger-ui.html"
                    ).permitAll();

                    if (securityEnabled) {
                        auth.requestMatchers("/api/v1/payments/**").authenticated()
                                .anyRequest().authenticated();
                    } else {
                        auth.anyRequest().permitAll();
                    }
                })
                .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.getWriter().write("{\"success\":false,\"message\":\"Unauthorized access\",\"data\":null}");
                }));

        if (securityEnabled) {
            http.addFilterBefore(new ApiKeyAuthenticationFilter(configuredApiKey),
                    UsernamePasswordAuthenticationFilter.class);
        }

        return http.build();
    }

    static class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

        private static final String API_KEY_HEADER = "X-API-KEY";
        private final String expectedApiKey;

        ApiKeyAuthenticationFilter(String expectedApiKey) {
            this.expectedApiKey = expectedApiKey;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request,
                                        HttpServletResponse response,
                                        FilterChain filterChain) throws ServletException, IOException {
            String providedKey = request.getHeader(API_KEY_HEADER);

            if (StringUtils.hasText(expectedApiKey) && StringUtils.hasText(providedKey)
                    && MessageDigest.isEqual(
                            expectedApiKey.getBytes(StandardCharsets.UTF_8),
                            providedKey.getBytes(StandardCharsets.UTF_8))) {
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        "service-client",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_SERVICE"))
                );
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }

            filterChain.doFilter(request, response);
        }
    }
}
