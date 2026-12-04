package com.foodhub.apigateway.security;

import com.foodhub.apigateway.config.JwtAuthProperties;
import com.nimbusds.jose.Algorithm;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.SignedJWT;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SupabaseReactiveJwtDecoder implements ReactiveJwtDecoder {

    private static final Logger log = LoggerFactory.getLogger(SupabaseReactiveJwtDecoder.class);

    private final JwtAuthProperties properties;
    private final Map<String, ReactiveJwtDecoder> jwksDecoders = new ConcurrentHashMap<>();
    private final Map<MacAlgorithm, ReactiveJwtDecoder> hmacDecoders = new ConcurrentHashMap<>();

    public SupabaseReactiveJwtDecoder(JwtAuthProperties properties) {
        this.properties = properties;
        String resolvedJwksUri = properties.resolveJwksUri();
        if (properties.isEnabled()
                && (resolvedJwksUri == null || resolvedJwksUri.isBlank())
                && (properties.getSecret() == null || properties.getSecret().isBlank())) {
            log.warn("Neither security.jwt.jwks-uri/project-url nor security.jwt.secret is configured; all JWT-authenticated requests will be rejected.");
        }
    }

    @Override
    public Mono<Jwt> decode(String token) throws JwtException {
        if (token == null || token.isBlank()) {
            return Mono.error(new JwtException("Bearer token must not be empty"));
        }

        Algorithm alg;
        try {
            alg = SignedJWT.parse(token).getHeader().getAlgorithm();
        } catch (ParseException ex) {
            return Mono.error(new JwtException("Malformed JWT token", ex));
        }

        if (alg == null || Algorithm.NONE.equals(alg)) {
            return Mono.error(new JwtException("Unsigned JWT tokens are rejected"));
        }

        try {
            return resolveDecoder(alg).decode(token);
        } catch (JwtException ex) {
            return Mono.error(ex);
        }
    }

    private ReactiveJwtDecoder resolveDecoder(Algorithm alg) {
        if (JWSAlgorithm.Family.HMAC_SHA.contains(alg)) {
            String secret = properties.getSecret();
            if (secret == null || secret.isBlank()) {
                throw new JwtException("HMAC JWT received, but security.jwt.secret is not configured");
            }
            MacAlgorithm macAlg = mapMacAlgorithm(alg);
            return hmacDecoders.computeIfAbsent(macAlg, a -> buildHmacDecoder(secret, a));
        }

        if (JWSAlgorithm.Family.RSA.contains(alg) || JWSAlgorithm.Family.EC.contains(alg)) {
            String jwksUri = properties.resolveJwksUri();
            if (jwksUri == null || jwksUri.isBlank()) {
                throw new JwtException("Asymmetric JWT received, but security.jwt.jwks-uri is not configured");
            }
            SignatureAlgorithm sigAlg = mapSignatureAlgorithm(alg);
            return jwksDecoders.computeIfAbsent(jwksUri + ":" + sigAlg.getName(),
                    key -> buildJwksDecoder(jwksUri, sigAlg));
        }

        throw new JwtException("Unsupported JWT algorithm: " + alg.getName());
    }

    private ReactiveJwtDecoder buildHmacDecoder(String secret, MacAlgorithm macAlgorithm) {
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), macAlgorithm.getName());
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withSecretKey(key)
                .macAlgorithm(macAlgorithm)
                .build();
        decoder.setJwtValidator(buildValidator());
        return decoder;
    }

    private ReactiveJwtDecoder buildJwksDecoder(String jwksUri, SignatureAlgorithm signatureAlgorithm) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwksUri)
                .jwsAlgorithm(signatureAlgorithm)
                .build();
        decoder.setJwtValidator(buildValidator());
        return decoder;
    }

    private OAuth2TokenValidator<Jwt> buildValidator() {
        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(new JwtTimestampValidator());

        if (properties.getIssuer() != null && !properties.getIssuer().isBlank()) {
            validators.add(new JwtIssuerValidator(properties.getIssuer().trim()));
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

    private MacAlgorithm mapMacAlgorithm(Algorithm alg) {
        if (JWSAlgorithm.HS256.equals(alg)) return MacAlgorithm.HS256;
        if (JWSAlgorithm.HS384.equals(alg)) return MacAlgorithm.HS384;
        if (JWSAlgorithm.HS512.equals(alg)) return MacAlgorithm.HS512;
        throw new JwtException("Unsupported HMAC algorithm: " + alg.getName());
    }

    private SignatureAlgorithm mapSignatureAlgorithm(Algorithm alg) {
        SignatureAlgorithm resolved = SignatureAlgorithm.from(alg.getName());
        if (resolved == null) {
            throw new JwtException("Unsupported signature algorithm: " + alg.getName());
        }
        return resolved;
    }
}
