package com.foodhub.userservice.service;

import com.foodhub.userservice.client.SupabaseAuthClient;
import com.foodhub.userservice.dto.UserResponse;
import com.foodhub.userservice.dto.auth.AuthResponse;
import com.foodhub.userservice.dto.auth.LoginRequest;
import com.foodhub.userservice.dto.auth.RefreshTokenRequest;
import com.foodhub.userservice.dto.auth.RegisterRequest;
import com.foodhub.userservice.entity.User;
import com.foodhub.userservice.entity.UserStatus;
import com.foodhub.userservice.exception.DuplicateResourceException;
import com.foodhub.userservice.exception.ForbiddenOperationException;
import com.foodhub.userservice.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final SupabaseAuthClient supabaseAuthClient;
    private final UserRepository userRepository;
    private final UserService userService;
    private final UserRoleService userRoleService;
    private final UserMapper userMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final EmailService emailService;

    public AuthService(
            SupabaseAuthClient supabaseAuthClient,
            UserRepository userRepository,
            UserService userService,
            UserRoleService userRoleService,
            UserMapper userMapper,
            BCryptPasswordEncoder passwordEncoder,
            EmailService emailService
    ) {
        this.supabaseAuthClient = supabaseAuthClient;
        this.userRepository = userRepository;
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("Email already in use");
        }

        SupabaseAuthClient.SupabaseAuthResult authResult = supabaseAuthClient.signUp(
                normalizedEmail,
                request.getPassword(),
                Map.of(
                        "first_name", request.getFirstName().trim(),
                        "last_name", request.getLastName().trim()
                )
        );

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setSupabaseUserId(authResult.supabaseUserId());
        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setPhone(request.getPhone() != null ? request.getPhone().trim() : null);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));

        User saved = userRepository.save(user);
        userRoleService.assignDefaultRoleIfEmpty(saved);
        userRoleService.syncSupabaseRoles(saved);

        sendWelcomeEmailSafely(saved);

        return AuthResponse.builder()
                .accessToken(authResult.accessToken())
                .refreshToken(authResult.refreshToken())
                .tokenType(authResult.tokenType())
                .expiresIn(authResult.expiresIn())
                .user(userMapper.toUserResponse(saved))
                .build();
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        boolean syncedBeforeSignIn = false;
        var existingOpt = userRepository.findByEmailWithRoles(normalizedEmail);
        if (existingOpt.isPresent()) {
            User existing = existingOpt.get();
            if (existing.getStatus() == UserStatus.ACTIVE
                    && existing.getSupabaseUserId() != null
                    && !existing.getSupabaseUserId().isBlank()) {
                userRoleService.syncSupabaseRoles(existing);
                syncedBeforeSignIn = true;
            }
        }

        SupabaseAuthClient.SupabaseAuthResult authResult =
                supabaseAuthClient.signInWithPassword(normalizedEmail, request.getPassword());

        User user = userService.findOrProvisionSupabaseUser(authResult.supabaseUserId(), normalizedEmail);
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenOperationException("User account is " + user.getStatus().name().toLowerCase());
        }

        if (!syncedBeforeSignIn) {
            userRoleService.syncSupabaseRoles(user);
        }

        return AuthResponse.builder()
                .accessToken(authResult.accessToken())
                .refreshToken(authResult.refreshToken())
                .tokenType(authResult.tokenType())
                .expiresIn(authResult.expiresIn())
                .user(userMapper.toUserResponse(user))
                .build();
    }

    @Transactional(readOnly = true)
    public AuthResponse refresh(RefreshTokenRequest request) {
        SupabaseAuthClient.SupabaseAuthResult authResult =
                supabaseAuthClient.refreshSession(request.getRefreshToken());

        UserResponse userResponse = null;
        if (authResult.supabaseUserId() != null || authResult.email() != null) {
            User user = userService.findOrProvisionSupabaseUser(authResult.supabaseUserId(), authResult.email());
            if (user.getStatus() != UserStatus.ACTIVE) {
                throw new ForbiddenOperationException("User account is " + user.getStatus().name().toLowerCase());
            }
            userResponse = userMapper.toUserResponse(user);
        }

        return AuthResponse.builder()
                .accessToken(authResult.accessToken())
                .refreshToken(authResult.refreshToken())
                .tokenType(authResult.tokenType())
                .expiresIn(authResult.expiresIn())
                .user(userResponse)
                .build();
    }

    @Transactional
    public UserResponse getCurrentUser(String supabaseUserId, String email) {
        User user = userService.findOrProvisionSupabaseUser(supabaseUserId, email);
        return userMapper.toUserResponse(user);
    }

    private void sendWelcomeEmailSafely(User user) {
        try {
            emailService.sendEmail(
                    user.getEmail(),
                    "Welcome to FoodHub",
                    "<p>Hello " + user.getFirstName() + ", welcome to FoodHub!</p>"
            );
        } catch (RuntimeException ex) {
            log.warn("Could not send welcome email to {}: {}", user.getEmail(), ex.getMessage());
        }
    }
}
