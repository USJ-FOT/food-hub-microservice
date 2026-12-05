package com.foodhub.userservice.controller;

import com.foodhub.userservice.dto.UserResponse;
import com.foodhub.userservice.dto.auth.AuthResponse;
import com.foodhub.userservice.dto.auth.LoginRequest;
import com.foodhub.userservice.dto.auth.RefreshTokenRequest;
import com.foodhub.userservice.dto.auth.RegisterRequest;
import com.foodhub.userservice.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication Controller", description = "Supabase-backed user registration, login, token refresh, and profile endpoints")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @Operation(summary = "Register a new user", description = "Registers a user in Supabase Auth and assigns the default CUSTOMER role")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "Login with email and password", description = "Authenticates via Supabase Auth and returns JWT tokens with FoodHub PostgreSQL roles")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh JWT session", description = "Exchanges a Supabase refresh token for a new access token")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user", description = "Returns the FoodHub user profile and roles for the current Bearer JWT")
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal Jwt jwt) {
        String supabaseUserId = jwt.getSubject();
        String email = jwt.getClaimAsString("email");
        return ResponseEntity.ok(authService.getCurrentUser(supabaseUserId, email));
    }
}
