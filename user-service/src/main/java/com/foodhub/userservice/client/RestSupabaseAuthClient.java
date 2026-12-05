package com.foodhub.userservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.foodhub.userservice.config.SupabaseProperties;
import com.foodhub.userservice.exception.SupabaseAuthException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.HashMap;
import java.util.Map;

@Component
public class RestSupabaseAuthClient implements SupabaseAuthClient {

    private static final Logger log = LoggerFactory.getLogger(RestSupabaseAuthClient.class);

    private final SupabaseProperties properties;
    private final RestClient restClient;

    public RestSupabaseAuthClient(SupabaseProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder().build();
    }

    @Override
    public SupabaseAuthResult signUp(String email, String password, Map<String, Object> userMetadata) {
        validatePublicConfig();
        Map<String, Object> body = new HashMap<>();
        body.put("email", email);
        body.put("password", password);
        if (userMetadata != null && !userMetadata.isEmpty()) {
            body.put("data", userMetadata);
        }

        SupabaseSessionPayload response = postAuthRequest(
                properties.normalizeProjectUrl() + "/auth/v1/signup",
                properties.getAnonKey(),
                body,
                "Supabase sign-up failed"
        );
        return toResult(response, email);
    }

    @Override
    public SupabaseAuthResult signInWithPassword(String email, String password) {
        validatePublicConfig();
        Map<String, Object> body = Map.of(
                "email", email,
                "password", password
        );

        SupabaseSessionPayload response = postAuthRequest(
                properties.normalizeProjectUrl() + "/auth/v1/token?grant_type=password",
                properties.getAnonKey(),
                body,
                "Invalid email or password"
        );
        return toResult(response, email);
    }

    @Override
    public SupabaseAuthResult refreshSession(String refreshToken) {
        validatePublicConfig();
        Map<String, Object> body = Map.of("refresh_token", refreshToken);

        SupabaseSessionPayload response = postAuthRequest(
                properties.normalizeProjectUrl() + "/auth/v1/token?grant_type=refresh_token",
                properties.getAnonKey(),
                body,
                "Failed to refresh Supabase session"
        );
        return toResult(response, null);
    }

    @Override
    public void updateUserAppMetadata(String supabaseUserId, Map<String, Object> appMetadata) {
        if (supabaseUserId == null || supabaseUserId.isBlank()) {
            return;
        }
        String serviceRoleKey = properties.getServiceRoleKey();
        String baseUrl = properties.normalizeProjectUrl();
        if (baseUrl.isBlank() || serviceRoleKey == null || serviceRoleKey.isBlank() || "test-key".equals(serviceRoleKey)) {
            log.debug("Skipping Supabase app_metadata sync for user {} because service role key is not configured", supabaseUserId);
            return;
        }

        try {
            restClient.put()
                    .uri(baseUrl + "/auth/v1/admin/users/" + supabaseUserId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        headers.set("apikey", serviceRoleKey);
                        if (!isOpaqueSecretKey(serviceRoleKey)) {
                            headers.setBearerAuth(serviceRoleKey);
                        }
                    })
                    .body(Map.of("app_metadata", appMetadata))
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {
                        HttpStatus status = HttpStatus.resolve(res.getStatusCode().value());
                        throw new SupabaseAuthException(
                                "Failed to sync roles with Supabase Auth Admin API",
                                status != null ? status : HttpStatus.BAD_GATEWAY
                        );
                    })
                    .toBodilessEntity();
        } catch (SupabaseAuthException ex) {
            throw ex;
        } catch (RestClientException ex) {
            log.warn("Unable to reach Supabase Admin API for user {}: {}", supabaseUserId, ex.getMessage());
            throw new SupabaseAuthException("Supabase Admin API unavailable", HttpStatus.BAD_GATEWAY, ex);
        }
    }

    static boolean isOpaqueSecretKey(String key) {
        return key.startsWith("sb_secret_") || key.chars().filter(c -> c == '.').count() != 2;
    }

    private SupabaseSessionPayload postAuthRequest(String url, String apiKey, Map<String, Object> body, String defaultErrorMessage) {
        try {
            SupabaseSessionPayload payload = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("apikey", apiKey)
                    .body(body)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {
                        int code = res.getStatusCode().value();
                        HttpStatus status = code == 400 || code == 401 ? HttpStatus.UNAUTHORIZED : HttpStatus.resolve(code);
                        throw new SupabaseAuthException(
                                defaultErrorMessage,
                                status != null ? status : HttpStatus.BAD_GATEWAY
                        );
                    })
                    .body(SupabaseSessionPayload.class);

            if (payload == null) {
                throw new SupabaseAuthException("Empty response from Supabase Auth", HttpStatus.BAD_GATEWAY);
            }
            return payload;
        } catch (SupabaseAuthException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new SupabaseAuthException("Failed to communicate with Supabase Auth", HttpStatus.BAD_GATEWAY, ex);
        }
    }

    private SupabaseAuthResult toResult(SupabaseSessionPayload payload, String fallbackEmail) {
        String userId = payload.user() != null && payload.user().id() != null
                ? payload.user().id()
                : payload.id();
        String email = payload.user() != null && payload.user().email() != null
                ? payload.user().email()
                : (payload.email() != null ? payload.email() : fallbackEmail);

        return new SupabaseAuthResult(
                userId,
                email,
                payload.accessToken(),
                payload.refreshToken(),
                payload.tokenType() != null ? payload.tokenType() : "Bearer",
                payload.expiresIn()
        );
    }

    private void validatePublicConfig() {
        if (properties.normalizeProjectUrl().isBlank()
                || properties.getAnonKey() == null
                || properties.getAnonKey().isBlank()) {
            throw new SupabaseAuthException("Supabase Auth is not configured", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SupabaseSessionPayload(
            String id,
            String email,
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("refresh_token") String refreshToken,
            @JsonProperty("token_type") String tokenType,
            @JsonProperty("expires_in") Long expiresIn,
            SupabaseUserPayload user
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SupabaseUserPayload(
            String id,
            String email
    ) {
    }
}
