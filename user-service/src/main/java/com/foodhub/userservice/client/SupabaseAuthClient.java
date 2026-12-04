package com.foodhub.userservice.client;

import java.util.Map;

public interface SupabaseAuthClient {

    SupabaseAuthResult signUp(String email, String password, Map<String, Object> userMetadata);

    SupabaseAuthResult signInWithPassword(String email, String password);

    SupabaseAuthResult refreshSession(String refreshToken);

    void updateUserAppMetadata(String supabaseUserId, Map<String, Object> appMetadata);

    record SupabaseAuthResult(
            String supabaseUserId,
            String email,
            String accessToken,
            String refreshToken,
            String tokenType,
            Long expiresIn
    ) {
    }
}
