package com.foodhub.userservice.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "supabase")
@Getter
@Setter
public class SupabaseProperties {
    private String projectUrl;
    private String anonKey;
    private String serviceRoleKey;
    private String jwtSecret;
    private String jwksUri;
    private String jwtIssuer;
    private String jwtAudience = "authenticated";

    public String resolveJwksUri() {
        if (jwksUri != null && !jwksUri.isBlank()) {
            return jwksUri.trim();
        }
        if (projectUrl != null && !projectUrl.isBlank()) {
            return normalizeBaseUrl(projectUrl) + "/auth/v1/.well-known/jwks.json";
        }
        return null;
    }

    public String resolveIssuer() {
        if (jwtIssuer != null && !jwtIssuer.isBlank()) {
            return jwtIssuer.trim();
        }
        return null;
    }

    public String normalizeProjectUrl() {
        return projectUrl == null ? "" : normalizeBaseUrl(projectUrl);
    }

    private String normalizeBaseUrl(String url) {
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
