package com.foodhub.userservice.service;

import com.foodhub.userservice.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Function;

/**
 * Issues and checks HMAC-signed, expiring tokens. Each token is bound to a purpose, and
 * optionally to some account state (the password hash) so it stops working once that changes.
 */
@Service
public class TokenService {

    public enum Purpose { ACCESS, VERIFY_EMAIL, RESET_PASSWORD }

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);
    private static final String ALGORITHM = "HmacSHA256";
    private final SecretKeySpec key;

    public TokenService(@Value("${auth.token-secret:}") String secret) {
        byte[] bytes;
        if (secret.isBlank()) {
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
            log.warn("AUTH_TOKEN_SECRET is not set: using a random key, so tokens and email links expire on restart.");
        } else {
            bytes = secret.getBytes(StandardCharsets.UTF_8);
        }
        this.key = new SecretKeySpec(bytes, ALGORITHM);
    }

    public String issue(Purpose purpose, UUID userId, Duration lifetime, String state) {
        String payload = userId + "." + Instant.now().plus(lifetime).getEpochSecond();
        return payload + "." + sign(purpose, payload, state);
    }

    /** Returns the user id if the token is authentic, unexpired and matches the current state. */
    public UUID verify(Purpose purpose, String token, Function<UUID, String> stateLookup) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length == 3 && Long.parseLong(parts[1]) > Instant.now().getEpochSecond()) {
                UUID userId = UUID.fromString(parts[0]);
                String expected = sign(purpose, parts[0] + "." + parts[1], stateLookup.apply(userId));
                if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                        parts[2].getBytes(StandardCharsets.UTF_8))) {
                    return userId;
                }
            }
        } catch (IllegalArgumentException e) {
            // Malformed token: handled below.
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "This link is invalid or has expired. Please request a new one.");
    }

    private String sign(Purpose purpose, String payload, String state) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            byte[] signature = mac.doFinal((purpose + "|" + payload + "|" + state).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Unable to sign token", e);
        }
    }
}
