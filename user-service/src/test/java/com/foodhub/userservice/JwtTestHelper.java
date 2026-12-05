package com.foodhub.userservice;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

public final class JwtTestHelper {

    private static final ECKey EC_KEY = generateEcKey();

    private JwtTestHelper() {
    }

    private static ECKey generateEcKey() {
        try {
            return new ECKeyGenerator(Curve.P_256)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.ES256)
                    .keyID("user-service-test-ec-1")
                    .generate();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to generate EC JWK for tests", e);
        }
    }

    public static String jwkSetJson() {
        return new JWKSet(EC_KEY.toPublicJWK()).toString();
    }

    public static String createToken(String subject, String email) {
        return createTokenWithClaims(subject, email, Map.of());
    }

    public static String createTokenWithClaims(String subject, String email, Map<String, Object> extraClaims) {
        try {
            JWTClaimsSet.Builder claimsBuilder = new JWTClaimsSet.Builder()
                    .subject(subject)
                    .audience("authenticated")
                    .issueTime(Date.from(Instant.now()))
                    .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                    .claim("email", email);

            if (extraClaims != null) {
                extraClaims.forEach(claimsBuilder::claim);
            }

            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.ES256)
                    .keyID(EC_KEY.getKeyID())
                    .build();
            SignedJWT signedJWT = new SignedJWT(header, claimsBuilder.build());
            signedJWT.sign(new ECDSASigner(EC_KEY));
            return signedJWT.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign ES256 test JWT", e);
        }
    }

    public static String createUnsupportedHs256Token(String subject, String email) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(subject)
                    .audience("authenticated")
                    .issueTime(Date.from(Instant.now()))
                    .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                    .claim("email", email)
                    .build();
            SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            signedJWT.sign(new MACSigner("test-super-secret-supabase-jwt-signing-key-32bytes!".getBytes(StandardCharsets.UTF_8)));
            return signedJWT.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign HS256 test JWT", e);
        }
    }
}
