package com.foodhub.apigateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "security.jwt")
public class JwtAuthProperties {

    private boolean enabled = true;
    private String projectUrl;
    private String jwksUri;
    private String secret;
    private String issuer;
    private String audience = "authenticated";
    private String userServiceUrl = "http://localhost:8081";
    private boolean roleFallbackEnabled = true;
    private long roleCacheTtlSeconds = 60;
    private String internalApiKey;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getProjectUrl() {
        return projectUrl;
    }

    public void setProjectUrl(String projectUrl) {
        this.projectUrl = projectUrl;
    }

    public String getJwksUri() {
        return jwksUri;
    }

    public void setJwksUri(String jwksUri) {
        this.jwksUri = jwksUri;
    }

    public String resolveJwksUri() {
        if (jwksUri != null && !jwksUri.isBlank()) {
            return jwksUri.trim();
        }
        if (projectUrl != null && !projectUrl.isBlank()) {
            String trimmed = projectUrl.trim();
            String base = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
            return base + "/auth/v1/.well-known/jwks.json";
        }
        return null;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }

    public String getUserServiceUrl() {
        return userServiceUrl;
    }

    public void setUserServiceUrl(String userServiceUrl) {
        this.userServiceUrl = userServiceUrl;
    }

    public boolean isRoleFallbackEnabled() {
        return roleFallbackEnabled;
    }

    public void setRoleFallbackEnabled(boolean roleFallbackEnabled) {
        this.roleFallbackEnabled = roleFallbackEnabled;
    }

    public long getRoleCacheTtlSeconds() {
        return roleCacheTtlSeconds;
    }

    public void setRoleCacheTtlSeconds(long roleCacheTtlSeconds) {
        this.roleCacheTtlSeconds = roleCacheTtlSeconds;
    }

    public String getInternalApiKey() {
        return internalApiKey;
    }

    public void setInternalApiKey(String internalApiKey) {
        this.internalApiKey = internalApiKey;
    }
}
