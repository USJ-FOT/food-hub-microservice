package com.foodhub.userservice.security;

import com.foodhub.userservice.config.SupabaseProperties;
import com.nimbusds.jose.Algorithm;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.SignedJWT;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SupabaseJwtDecoder implements JwtDecoder {

    private static final Logger log = LoggerFactory.getLogger(SupabaseJwtDecoder.class);

    private final SupabaseProperties properties;
    private final Map<String, JwtDecoder> jwksDecoders = new ConcurrentHashMap<>();

    public SupabaseJwtDecoder(SupabaseProperties properties) {
        this.properties = properties;
    }

    @Override
    public Jwt decode(String token) throws JwtException {
        if (token == null || token.isBlank()) {
            throw new BadJwtException("Bearer token must not be empty");
        }

        Algorithm alg = extractAlgorithm(token);
        if (alg == null || Algorithm.NONE.equals(alg)) {
            throw new BadJwtException("Unsigned JWT tokens are rejected");
        }

        JwtDecoder delegate = resolveDecoder(alg);
        return delegate.decode(token);
    }

    private Algorithm extractAlgorithm(String token) {
        try {
            SignedJWT signedJwt = SignedJWT.parse(token);
            return signedJwt.getHeader().getAlgorithm();
        } catch (ParseException ex) {
            throw new BadJwtException("Malformed JWT token", ex);
        }
    }

    private JwtDecoder resolveDecoder(Algorithm alg) {
        if (!JWSAlgorithm.Family.RSA.contains(alg) && !JWSAlgorithm.Family.EC.contains(alg)) {
            throw new BadJwtException("Unsupported JWT algorithm: " + alg.getName());
        }

        String jwksUri = properties.resolveJwksUri();
        if (jwksUri == null || jwksUri.isBlank()) {
            throw new JwtException("Asymmetric JWT received, but supabase.jwks-uri is not configured");
        }

        SignatureAlgorithm sigAlg = mapSignatureAlgorithm(alg);
        return jwksDecoders.computeIfAbsent(jwksUri + ":" + sigAlg.getName(),
                key -> buildJwksDecoder(jwksUri, sigAlg));
    }

    private JwtDecoder buildJwksDecoder(String jwksUri, SignatureAlgorithm signatureAlgorithm) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri)
                .jwsAlgorithm(signatureAlgorithm)
                .build();
        decoder.setJwtValidator(buildValidator());
        log.debug("Initialized JWKS JwtDecoder for {} with algorithm {}", jwksUri, signatureAlgorithm.getName());
        return decoder;
    }

    private OAuth2TokenValidator<Jwt> buildValidator() {
        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(new JwtTimestampValidator());

        String issuer = properties.resolveIssuer();
        if (issuer != null) {
            validators.add(new JwtIssuerValidator(issuer));
        }

        String audience = properties.getJwtAudience();
        if (audience != null && !audience.isBlank()) {
            validators.add(jwt -> {
                List<String> aud = jwt.getAudience();
                if (aud != null && aud.contains(audience)) {
                    return OAuth2TokenValidatorResult.success();
                }
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "JWT missing required audience: " + audience, null)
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
}
