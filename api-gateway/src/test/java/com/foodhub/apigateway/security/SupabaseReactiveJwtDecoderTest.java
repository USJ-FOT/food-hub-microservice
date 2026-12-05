package com.foodhub.apigateway.security;

import com.foodhub.apigateway.config.JwtAuthProperties;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtException;
import reactor.test.StepVerifier;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SupabaseReactiveJwtDecoderTest {

    @Test
    void validatesValidHs256TokenAndRejectsInvalidTokens() {
        JwtAuthProperties props = new JwtAuthProperties();
        props.setSecret(GatewayJwtTestHelper.TEST_SECRET);
        props.setAudience("authenticated");
        SupabaseReactiveJwtDecoder decoder = new SupabaseReactiveJwtDecoder(props);

        String valid = GatewayJwtTestHelper.signHs256("sub-123", "a@b.com", List.of("CUSTOMER"), 300);
        StepVerifier.create(decoder.decode(valid))
                .assertNext(jwt -> {
                    assertThat(jwt.getSubject()).isEqualTo("sub-123");
                    assertThat(jwt.getClaimAsString("email")).isEqualTo("a@b.com");
                })
                .verifyComplete();

        String expired = GatewayJwtTestHelper.signHs256("sub-123", "a@b.com", List.of("CUSTOMER"), -120);
        StepVerifier.create(decoder.decode(expired))
                .expectError(JwtException.class)
                .verify();

        String tampered = valid.substring(0, valid.lastIndexOf('.') + 1) + "tamperedSignature";
        StepVerifier.create(decoder.decode(tampered))
                .expectError(JwtException.class)
                .verify();

        String wrongAudience = GatewayJwtTestHelper.signHs256(
                GatewayJwtTestHelper.TEST_SECRET, "sub-123", "a@b.com", "wrong-aud", List.of("CUSTOMER"), 300);
        StepVerifier.create(decoder.decode(wrongAudience))
                .expectError(JwtException.class)
                .verify();

        String unsignedHeader = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"hacker\"}".getBytes(StandardCharsets.UTF_8));
        StepVerifier.create(decoder.decode(unsignedHeader + "." + payload + "."))
                .expectError(BadJwtException.class)
                .verify();

        StepVerifier.create(decoder.decode("not-a-jwt"))
                .expectError(BadJwtException.class)
                .verify();
    }

    @Test
    void validatesAsymmetricRs256AndEs256TokensAgainstProjectUrlDerivedJwksEndpoint() throws Exception {
        RSAKey rsaKey = new RSAKeyGenerator(2048).keyID("test-rsa-1").generate();
        ECKey ecKey = new ECKeyGenerator(Curve.P_256).keyID("test-ec-1").generate();
        byte[] jwkSetJson = new JWKSet(List.of(rsaKey.toPublicJWK(), ecKey.toPublicJWK()))
                .toString()
                .getBytes(StandardCharsets.UTF_8);

        HttpServer jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/auth/v1/.well-known/jwks.json", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwkSetJson.length);
            exchange.getResponseBody().write(jwkSetJson);
            exchange.close();
        });
        jwksServer.start();

        try {
            int port = jwksServer.getAddress().getPort();
            JwtAuthProperties props = new JwtAuthProperties();
            props.setProjectUrl("http://127.0.0.1:" + port);
            props.setAudience("authenticated");
            SupabaseReactiveJwtDecoder decoder = new SupabaseReactiveJwtDecoder(props);

            String rs256Token = GatewayJwtTestHelper.signRs256(rsaKey, "rsa-user-1", "rsa@foodhub.com", List.of("ADMIN"));
            StepVerifier.create(decoder.decode(rs256Token))
                    .assertNext(jwt -> {
                        assertThat(jwt.getSubject()).isEqualTo("rsa-user-1");
                        assertThat(jwt.getClaimAsString("email")).isEqualTo("rsa@foodhub.com");
                    })
                    .verifyComplete();

            String es256Token = GatewayJwtTestHelper.signEs256(ecKey, "ec-user-1", "ec@foodhub.com", List.of("CUSTOMER"));
            StepVerifier.create(decoder.decode(es256Token))
                    .assertNext(jwt -> {
                        assertThat(jwt.getSubject()).isEqualTo("ec-user-1");
                        assertThat(jwt.getClaimAsString("email")).isEqualTo("ec@foodhub.com");
                    })
                    .verifyComplete();
        } finally {
            jwksServer.stop(0);
        }
    }

    @Test
    void discoversJwksUriFromUserServiceWhenLocalJwksUriAndProjectUrlAreUnset() throws Exception {
        ECKey ecKey = new ECKeyGenerator(Curve.P_256).keyID("fallback-ec-1").generate();
        byte[] jwkSetJson = new JWKSet(List.of(ecKey.toPublicJWK()))
                .toString()
                .getBytes(StandardCharsets.UTF_8);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        server.createContext("/auth/v1/.well-known/jwks.json", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwkSetJson.length);
            exchange.getResponseBody().write(jwkSetJson);
            exchange.close();
        });
        server.createContext("/api/users/internal/jwt-config", exchange -> {
            String key = exchange.getRequestHeaders().getFirst("X-Gateway-Internal-Key");
            if (!"internal-secret".equals(key)) {
                exchange.sendResponseHeaders(403, -1);
                exchange.close();
                return;
            }
            byte[] payload = ("{\"jwksUri\":\"http://127.0.0.1:" + port + "/auth/v1/.well-known/jwks.json\",\"issuer\":null}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, payload.length);
            exchange.getResponseBody().write(payload);
            exchange.close();
        });
        server.start();

        try {
            JwtAuthProperties props = new JwtAuthProperties();
            props.setUserServiceUrl("http://127.0.0.1:" + port);
            props.setInternalApiKey("internal-secret");
            props.setAudience("authenticated");
            SupabaseReactiveJwtDecoder decoder = new SupabaseReactiveJwtDecoder(props);

            String es256Token = GatewayJwtTestHelper.signEs256(ecKey, "ec-fallback-1", "ec@foodhub.com", List.of("CUSTOMER"));
            StepVerifier.create(decoder.decode(es256Token))
                    .assertNext(jwt -> {
                        assertThat(jwt.getSubject()).isEqualTo("ec-fallback-1");
                        assertThat(jwt.getClaimAsString("email")).isEqualTo("ec@foodhub.com");
                    })
                    .verifyComplete();
        } finally {
            server.stop(0);
        }
    }
}
