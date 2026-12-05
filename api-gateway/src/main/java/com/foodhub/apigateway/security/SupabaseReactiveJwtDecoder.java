package com.foodhub.apigateway.security;

import com.foodhub.apigateway.config.JwtAuthProperties;
import com.nimbusds.jose.Algorithm;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.SignedJWT;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.text.ParseException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

@Component
public class SupabaseReactiveJwtDecoder implements ReactiveJwtDecoder {

    private static final Logger log = LoggerFactory.getLogger(SupabaseReactiveJwtDecoder.class);
    private static final String INTERNAL_KEY_HEADER = "X-Gateway-Internal-Key";

    private final JwtAuthProperties properties;
    private final WebClient webClient;
    private final Map<String, ReactiveJwtDecoder> jwksDecoders = new ConcurrentHashMap<>();
    private final AtomicReference<ResolvedJwtConfig> discoveredJwtConfig = new AtomicReference<>();

    public SupabaseReactiveJwtDecoder(JwtAuthProperties properties) {
        this(properties, WebClient.builder());
    }

    @Autowired
    public SupabaseReactiveJwtDecoder(
            JwtAuthProperties properties,
            ObjectProvider<WebClient.Builder> webClientBuilderProvider
    ) {
        this(properties, webClientBuilderProvider.getIfAvailable(WebClient::builder));
    }

    private SupabaseReactiveJwtDecoder(JwtAuthProperties properties, WebClient.Builder webClientBuilder) {
        this.properties = properties;
        this.webClient = webClientBuilder.build();
        String resolvedJwksUri = properties.resolveJwksUri();
        if (properties.isEnabled() && (resolvedJwksUri == null || resolvedJwksUri.isBlank())) {
            if (canDiscoverFromUserService()) {
                log.info("security.jwt.jwks-uri/project-url is not configured; asymmetric JWT verification will fall back to user-service ({}/api/users/internal/jwt-config).",
                        normalizeBaseUrl(properties.getUserServiceUrl()));
            } else {
                log.warn("security.jwt.jwks-uri/project-url is not configured; all JWT-authenticated requests will be rejected.");
            }
        }
    }

    @Override
    public Mono<Jwt> decode(String token) throws JwtException {
        if (token == null || token.isBlank()) {
            return Mono.error(new BadJwtException("Bearer token must not be empty"));
        }

        Algorithm alg;
        try {
            alg = SignedJWT.parse(token).getHeader().getAlgorithm();
        } catch (ParseException ex) {
            return Mono.error(new BadJwtException("Malformed JWT token", ex));
        }

        if (alg == null || Algorithm.NONE.equals(alg)) {
            return Mono.error(new BadJwtException("Unsigned JWT tokens are rejected"));
        }

        return resolveDecoder(alg)
                .flatMap(decoder -> decoder.decode(token));
    }

    private Mono<ReactiveJwtDecoder> resolveDecoder(Algorithm alg) {
        if (!JWSAlgorithm.Family.RSA.contains(alg) && !JWSAlgorithm.Family.EC.contains(alg)) {
            return Mono.error(new BadJwtException("Unsupported JWT algorithm: " + alg.getName()));
        }

        SignatureAlgorithm sigAlg;
        try {
            sigAlg = mapSignatureAlgorithm(alg);
        } catch (JwtException ex) {
            return Mono.error(ex);
        }

        return resolveJwtConfig()
                .map(config -> jwksDecoders.computeIfAbsent(
                        config.jwksUri() + ":" + sigAlg.getName() + ":" + (config.issuer() != null ? config.issuer() : ""),
                        key -> buildJwksDecoder(config.jwksUri(), config.issuer(), sigAlg)));
    }

    private Mono<ResolvedJwtConfig> resolveJwtConfig() {
        String localJwksUri = properties.resolveJwksUri();
        String localIssuer = normalizeBlankToNull(properties.getIssuer());
        if (localJwksUri != null && !localJwksUri.isBlank()) {
            return Mono.just(new ResolvedJwtConfig(localJwksUri.trim(), localIssuer));
        }

        ResolvedJwtConfig cached = discoveredJwtConfig.get();
        if (cached != null && cached.jwksUri() != null && !cached.jwksUri().isBlank()) {
            return Mono.just(cached);
        }

        if (!canDiscoverFromUserService()) {
            return Mono.error(new JwtException("Asymmetric JWT received, but security.jwt.jwks-uri is not configured"));
        }

        String baseUrl = normalizeBaseUrl(properties.getUserServiceUrl());
        return webClient.get()
                .uri(baseUrl + "/api/users/internal/jwt-config")
                .header(INTERNAL_KEY_HEADER, properties.getInternalApiKey())
                .retrieve()
                .bodyToMono(InternalJwtConfigPayload.class)
                .timeout(Duration.ofSeconds(3))
                .flatMap(payload -> {
                    String remoteJwksUri = normalizeBlankToNull(payload.jwksUri());
                    if (remoteJwksUri == null) {
                        return Mono.error(new JwtException(
                                "Asymmetric JWT received, but security.jwt.jwks-uri is not configured"));
                    }
                    String effectiveIssuer = localIssuer != null ? localIssuer : normalizeBlankToNull(payload.issuer());
                    ResolvedJwtConfig resolved = new ResolvedJwtConfig(remoteJwksUri, effectiveIssuer);
                    discoveredJwtConfig.compareAndSet(null, resolved);
                    log.info("Discovered JWKS URI from user-service: {}", remoteJwksUri);
                    return Mono.just(resolved);
                })
                .onErrorResume(JwtException.class, Mono::error)
                .onErrorResume(ex -> {
                    log.warn("Failed to discover JWKS URI from user-service ({}): {}", baseUrl, ex.getMessage());
                    return Mono.error(new JwtException(
                            "Asymmetric JWT received, but security.jwt.jwks-uri is not configured", ex));
                });
    }

    private boolean canDiscoverFromUserService() {
        return properties.getUserServiceUrl() != null
                && !properties.getUserServiceUrl().isBlank()
                && properties.getInternalApiKey() != null
                && !properties.getInternalApiKey().isBlank();
    }

    private ReactiveJwtDecoder buildJwksDecoder(String jwksUri, String issuer, SignatureAlgorithm signatureAlgorithm) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwksUri)
                .jwsAlgorithm(signatureAlgorithm)
                .build();
        decoder.setJwtValidator(buildValidator(issuer));
        return decoder;
    }

    private OAuth2TokenValidator<Jwt> buildValidator(String issuer) {
        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(new JwtTimestampValidator());

        if (issuer != null && !issuer.isBlank()) {
            validators.add(new JwtIssuerValidator(issuer.trim()));
        }

        if (properties.getAudience() != null && !properties.getAudience().isBlank()) {
            String requiredAudience = properties.getAudience().trim();
            validators.add(jwt -> {
                List<String> aud = jwt.getAudience();
                if (aud != null && aud.contains(requiredAudience)) {
                    return OAuth2TokenValidatorResult.success();
                }
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "JWT missing required audience: " + requiredAudience, null)
                );
            });
        }

        return new DelegatingOAuth2TokenValidator<>(validators);
    }

    private SignatureAlgorithm mapSignatureAlgorithm(Algorithm alg) {
        SignatureAlgorithm resolved = SignatureAlgorithm.from(alg.getName());
        if (resolved == null) {
            throw new BadJwtException("Unsupported signature algorithm: " + alg.getName());
        }
        return resolved;
    }

    private String normalizeBaseUrl(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private String normalizeBlankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record ResolvedJwtConfig(String jwksUri, String issuer) {
    }

    private record InternalJwtConfigPayload(String jwksUri, String issuer) {
    }
}
