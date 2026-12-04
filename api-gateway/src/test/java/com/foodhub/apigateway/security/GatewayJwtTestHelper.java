package com.foodhub.apigateway.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

public final class GatewayJwtTestHelper {

    public static final String TEST_SECRET = "test-super-secret-supabase-jwt-signing-key-32bytes!";

    private GatewayJwtTestHelper() {
    }

    public static String signHs256(String subject, String email, List<String> appRoles, long ttlSeconds) {
        return signHs256(TEST_SECRET, subject, email, "authenticated", appRoles, ttlSeconds);
    }

    public static String signHs256(
            String secret,
            String subject,
            String email,
            String audience,
            List<String> appRoles,
            long ttlSeconds
    ) {
        try {
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .subject(subject)
                    .audience(audience)
                    .issueTime(Date.from(Instant.now()))
                    .expirationTime(Date.from(Instant.now().plusSeconds(ttlSeconds)))
                    .claim("email", email)
                    .claim("role", "authenticated");

            if (appRoles != null) {
                claims.claim("app_metadata", Map.of("roles", appRoles));
            }

            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims.build());
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign HS256 test JWT", ex);
        }
    }

    public static String signRs256(RSAKey rsaKey, String subject, String email, List<String> appRoles) {
        try {
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .subject(subject)
                    .audience("authenticated")
                    .issueTime(Date.from(Instant.now()))
                    .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                    .claim("email", email)
                    .claim("role", "authenticated");

            if (appRoles != null) {
                claims.claim("app_metadata", Map.of("roles", appRoles));
            }

            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .keyID(rsaKey.getKeyID())
                    .build();
            SignedJWT jwt = new SignedJWT(header, claims.build());
            jwt.sign(new RSASSASigner(rsaKey));
            return jwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign RS256 test JWT", ex);
        }
    }

    public static String signEs256(ECKey ecKey, String subject, String email, List<String> appRoles) {
        try {
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .subject(subject)
                    .audience("authenticated")
                    .issueTime(Date.from(Instant.now()))
                    .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                    .claim("email", email)
                    .claim("role", "authenticated");

            if (appRoles != null) {
                claims.claim("app_metadata", Map.of("roles", appRoles));
            }

            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.ES256)
                    .keyID(ecKey.getKeyID())
                    .build();
            SignedJWT jwt = new SignedJWT(header, claims.build());
            jwt.sign(new ECDSASigner(ecKey));
            return jwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign ES256 test JWT", ex);
        }
    }
}
