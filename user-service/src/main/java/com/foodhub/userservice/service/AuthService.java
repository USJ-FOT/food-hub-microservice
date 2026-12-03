package com.foodhub.userservice.service;

import com.foodhub.userservice.dto.*;
import com.foodhub.userservice.entity.User;
import com.foodhub.userservice.entity.UserStatus;
import com.foodhub.userservice.exception.ApiException;
import com.foodhub.userservice.repository.UserRepository;
import com.foodhub.userservice.service.TokenService.Purpose;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final Duration ACCESS_LIFETIME = Duration.ofHours(1);
    private static final Duration VERIFY_LIFETIME = Duration.ofHours(24);
    private static final Duration RESET_LIFETIME = Duration.ofHours(1);

    private final UserRepository userRepository;
    private final EmailService emailService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final boolean requireEmailVerification;
    private final String frontendUrl;

    public AuthService(UserRepository userRepository,
                       EmailService emailService,
                       BCryptPasswordEncoder passwordEncoder,
                       TokenService tokenService,
                       @Value("${auth.require-email-verification:true}") boolean requireEmailVerification,
                       @Value("${auth.frontend-url:http://localhost:3000}") String frontendUrl) {
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.requireEmailVerification = requireEmailVerification;
        this.frontendUrl = frontendUrl;
    }

    public SignUpResponse signUp(SignUpRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already registered. Please log in or use another email.");
        }

        User user = new User();
        user.setEmail(email);
        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setPhone(request.getPhone());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(false);

        User savedUser = userRepository.save(user);

        String message;
        if (sendConfirmation(savedUser)) {
            message = "Sign-up successful! Check your email to verify your account.";
        } else if (requireEmailVerification) {
            message = "Account created, but we could not send the verification email. Please request a new one later.";
        } else {
            message = "Sign-up successful! You can now log in.";
        }

        return new SignUpResponse(savedUser.getId().toString(), savedUser.getEmail(), message, "/verify-email");
    }

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.getEmail().trim())
                .filter(u -> passwordEncoder.matches(request.getPassword(), u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password."));

        if (requireEmailVerification && !Boolean.TRUE.equals(user.getEmailVerified())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Please verify your email before logging in.");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Your account is not active.");
        }

        String accessToken = tokenService.issue(Purpose.ACCESS, user.getId(), ACCESS_LIFETIME, "");
        return new LoginResponse(accessToken, "Bearer", ACCESS_LIFETIME.toSeconds(), UserService.toResponse(user));
    }

    public AuthResponse verifyEmail(String token) {
        UUID userId = tokenService.verify(Purpose.VERIFY_EMAIL, token, id -> "");
        User user = requireUser(userId);
        if (!Boolean.TRUE.equals(user.getEmailVerified())) {
            user.setEmailVerified(true);
            user.setEmailVerifiedAt(LocalDateTime.now());
            userRepository.save(user);
        }
        return new AuthResponse(true, "Email verified successfully. You can now log in.");
    }

    public AuthResponse forgotPassword(String email) {
        userRepository.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {
            String token = tokenService.issue(Purpose.RESET_PASSWORD, user.getId(), RESET_LIFETIME, user.getPasswordHash());
            String link = frontendUrl + "/reset-password?token=" + token;
            send(user.getEmail(), "Reset Your Password",
                    generatePasswordResetEmailHtml(HtmlUtils.htmlEscape(user.getFirstName()), link));
        });
        // Same answer either way, so this endpoint does not reveal which emails exist.
        return new AuthResponse(true, "If this email exists, you will receive a password reset link.");
    }

    public AuthResponse resetPassword(String token, String newPassword) {
        UUID userId = tokenService.verify(Purpose.RESET_PASSWORD, token,
                id -> userRepository.findById(id).map(User::getPasswordHash).orElse(""));
        User user = requireUser(userId);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        // The reset link was delivered to this address, which also proves ownership of it.
        if (!Boolean.TRUE.equals(user.getEmailVerified())) {
            user.setEmailVerified(true);
            user.setEmailVerifiedAt(LocalDateTime.now());
        }
        userRepository.save(user);
        return new AuthResponse(true, "Password reset successfully. You can now log in with your new password.");
    }

    public AuthResponse resendConfirmation(String email) {
        Optional<User> user = userRepository.findByEmailIgnoreCase(email.trim())
                .filter(u -> !Boolean.TRUE.equals(u.getEmailVerified()));
        user.ifPresent(this::sendConfirmation);
        return new AuthResponse(true, "If this email needs verification, you will receive a confirmation link.");
    }

    private User requireUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "This account no longer exists."));
    }

    private boolean sendConfirmation(User user) {
        String token = tokenService.issue(Purpose.VERIFY_EMAIL, user.getId(), VERIFY_LIFETIME, "");
        String link = frontendUrl + "/verify-email?token=" + token;
        return send(user.getEmail(), "Confirm Your Email",
                generateConfirmationEmailHtml(HtmlUtils.htmlEscape(user.getFirstName()), link));
    }

    private boolean send(String to, String subject, String html) {
        try {
            emailService.sendEmail(to, subject, html);
            return true;
        } catch (Exception e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            log.warn("Failed to send '{}' email: {}", subject, cause.getMessage());
            return false;
        }
    }

    private String generateConfirmationEmailHtml(String firstName, String confirmationLink) {
        return String.format(
                "<html><body>" +
                "<h2>Welcome, %s!</h2>" +
                "<p>Please confirm your email address by clicking the button below:</p>" +
                "<a href='%s' style='background-color: #4CAF50; color: white; padding: 10px 20px; text-decoration: none;'>" +
                "Confirm Email</a>" +
                "<p>Or copy and paste this link in your browser:</p>" +
                "<p>%s</p>" +
                "<p>This link expires in 24 hours.</p>" +
                "</body></html>",
                firstName, confirmationLink, confirmationLink
        );
    }

    private String generatePasswordResetEmailHtml(String firstName, String resetLink) {
        return String.format(
                "<html><body>" +
                "<h2>Password Reset Request</h2>" +
                "<p>Hi %s,</p>" +
                "<p>You requested to reset your password. Click the button below:</p>" +
                "<a href='%s' style='background-color: #4CAF50; color: white; padding: 10px 20px; text-decoration: none;'>" +
                "Reset Password</a>" +
                "<p>Or copy and paste this link in your browser:</p>" +
                "<p>%s</p>" +
                "<p>This link expires in 1 hour.</p>" +
                "<p>If you didn't request this, ignore this email.</p>" +
                "</body></html>",
                firstName, resetLink, resetLink
        );
    }
}
