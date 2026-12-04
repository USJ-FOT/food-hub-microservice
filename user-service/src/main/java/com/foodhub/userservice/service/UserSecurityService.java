package com.foodhub.userservice.service;

import com.foodhub.userservice.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service("userSecurityService")
public class UserSecurityService {

    private final UserRepository userRepository;

    public UserSecurityService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public boolean isOwner(String targetUserId, Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        if (!(authentication.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }
        UUID parsedId;
        try {
            parsedId = UUID.fromString(targetUserId);
        } catch (IllegalArgumentException ex) {
            return false;
        }

        String subject = jwt.getSubject();
        String email = jwt.getClaimAsString("email");

        return userRepository.findById(parsedId)
                .map(user -> (subject != null && (subject.equals(user.getId().toString()) || subject.equals(user.getSupabaseUserId())))
                        || (email != null && email.equalsIgnoreCase(user.getEmail())))
                .orElse(false);
    }

    public boolean isMatchingEmail(String targetEmail, Authentication authentication) {
        if (targetEmail == null || authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        if (!(authentication.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }
        String email = jwt.getClaimAsString("email");
        return email != null && email.equalsIgnoreCase(targetEmail);
    }
}
