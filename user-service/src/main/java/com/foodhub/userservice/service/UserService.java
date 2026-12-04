package com.foodhub.userservice.service;

import com.foodhub.userservice.dto.UserCreateRequest;
import com.foodhub.userservice.dto.UserResponse;
import com.foodhub.userservice.dto.UserUpdateRequest;
import com.foodhub.userservice.entity.User;
import com.foodhub.userservice.entity.UserStatus;
import com.foodhub.userservice.exception.DuplicateResourceException;
import com.foodhub.userservice.exception.ResourceNotFoundException;
import com.foodhub.userservice.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final UserRoleService userRoleService;
    private final UserMapper userMapper;

    public UserService(
            UserRepository userRepository,
            BCryptPasswordEncoder passwordEncoder,
            UserRoleService userRoleService,
            UserMapper userMapper
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.userRoleService = userRoleService;
        this.userMapper = userMapper;
    }

    @Transactional
    public UserResponse createUser(UserCreateRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateResourceException("Email already in use");
        }

        User user = new User();
        user.setEmail(request.getEmail().trim().toLowerCase());
        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));

        User savedUser = userRepository.save(user);
        userRoleService.assignDefaultRoleIfEmpty(savedUser);
        return userMapper.toUserResponse(savedUser);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(String id) {
        UUID parsedId = parseUuid(id);
        User user = userRepository.findByIdWithRoles(parsedId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return userMapper.toUserResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserByEmail(String email) {
        User user = userRepository.findByEmailWithRoles(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
        return userMapper.toUserResponse(user);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAllWithRoles()
                .stream()
                .map(userMapper::toUserResponse)
                .toList();
    }

    @Transactional
    public UserResponse updateUser(String id, UserUpdateRequest request) {
        UUID parsedId = parseUuid(id);
        User user = userRepository.findByIdWithRoles(parsedId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));

        if (request.getFirstName() != null && !request.getFirstName().isBlank()) {
            user.setFirstName(request.getFirstName().trim());
        }
        if (request.getLastName() != null && !request.getLastName().isBlank()) {
            user.setLastName(request.getLastName().trim());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone().trim());
        }

        User updated = userRepository.save(user);
        return userMapper.toUserResponse(updated);
    }

    @Transactional
    public UserResponse updateUserStatus(String id, UserStatus status) {
        UUID parsedId = parseUuid(id);
        User user = userRepository.findByIdWithRoles(parsedId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        user.setStatus(status);
        User updated = userRepository.save(user);
        return userMapper.toUserResponse(updated);
    }

    @Transactional
    public void deleteUser(String id) {
        UUID parsedId = parseUuid(id);
        if (!userRepository.existsById(parsedId)) {
            throw new ResourceNotFoundException("User not found with id: " + id);
        }
        userRepository.deleteById(parsedId);
    }

    @Transactional
    public User findOrProvisionSupabaseUser(String supabaseUserId, String email) {
        if (supabaseUserId != null && !supabaseUserId.isBlank()) {
            var bySupabase = userRepository.findBySupabaseUserIdWithRoles(supabaseUserId);
            if (bySupabase.isPresent()) {
                return bySupabase.get();
            }
        }
        if (email != null && !email.isBlank()) {
            var byEmail = userRepository.findByEmailWithRoles(email);
            if (byEmail.isPresent()) {
                User existing = byEmail.get();
                if (existing.getSupabaseUserId() == null && supabaseUserId != null && !supabaseUserId.isBlank()) {
                    existing.setSupabaseUserId(supabaseUserId);
                    existing = userRepository.save(existing);
                }
                userRoleService.assignDefaultRoleIfEmpty(existing);
                return existing;
            }
        }

        User provisioned = new User();
        provisioned.setSupabaseUserId(supabaseUserId);
        provisioned.setEmail(email != null ? email.trim().toLowerCase() : supabaseUserId + "@supabase.local");
        provisioned.setFirstName("FoodHub");
        provisioned.setLastName("User");
        provisioned.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        provisioned.setEmailVerified(true);

        User saved = userRepository.save(provisioned);
        userRoleService.assignDefaultRoleIfEmpty(saved);
        return saved;
    }

    private UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid user ID UUID: " + raw);
        }
    }
}
