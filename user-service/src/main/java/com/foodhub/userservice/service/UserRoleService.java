package com.foodhub.userservice.service;

import com.foodhub.userservice.client.SupabaseAuthClient;
import com.foodhub.userservice.dto.role.UserRolesResponse;
import com.foodhub.userservice.entity.Role;
import com.foodhub.userservice.entity.RoleName;
import com.foodhub.userservice.entity.User;
import com.foodhub.userservice.entity.UserRole;
import com.foodhub.userservice.entity.UserRoleId;
import com.foodhub.userservice.entity.UserStatus;
import com.foodhub.userservice.exception.ResourceNotFoundException;
import com.foodhub.userservice.repository.UserRepository;
import com.foodhub.userservice.repository.UserRoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class UserRoleService {

    private static final Logger log = LoggerFactory.getLogger(UserRoleService.class);

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RoleService roleService;
    private final SupabaseAuthClient supabaseAuthClient;
    private final UserMapper userMapper;

    public UserRoleService(
            UserRepository userRepository,
            UserRoleRepository userRoleRepository,
            RoleService roleService,
            SupabaseAuthClient supabaseAuthClient,
            UserMapper userMapper
    ) {
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.roleService = roleService;
        this.supabaseAuthClient = supabaseAuthClient;
        this.userMapper = userMapper;
    }

    @Transactional(readOnly = true)
    public UserRolesResponse getUserRoles(String userId) {
        UUID parsedId = parseUuid(userId, "userId");
        User user = userRepository.findByIdWithRoles(parsedId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        return userMapper.toUserRolesResponse(user);
    }

    @Transactional
    public UserRolesResponse assignRole(String userId, RoleName roleName) {
        UUID parsedId = parseUuid(userId, "userId");
        User user = userRepository.findByIdWithRoles(parsedId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        Role role = roleService.getOrCreateRole(roleName);

        if (!userRoleRepository.existsByIdUserIdAndIdRoleId(user.getId(), role.getId())) {
            UserRole userRole = new UserRole();
            userRole.setId(new UserRoleId(user.getId(), role.getId()));
            userRole.setUser(user);
            userRole.setRole(role);
            UserRole savedRole = userRoleRepository.saveAndFlush(userRole);
            user.getRoles().add(savedRole);
        }

        syncSupabaseRoles(user);
        return userMapper.toUserRolesResponse(user);
    }

    @Transactional
    public UserRolesResponse revokeRole(String userId, RoleName roleName) {
        UUID parsedId = parseUuid(userId, "userId");
        User user = userRepository.findByIdWithRoles(parsedId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        Role role = roleService.getRequiredRole(roleName);

        Set<String> currentRoles = userMapper.extractRoleNames(user);
        if (currentRoles.contains(roleName.name()) && currentRoles.size() <= 1) {
            throw new IllegalArgumentException("User must retain at least one role");
        }

        boolean removed = user.getRoles().removeIf(
                ur -> ur.getRole() != null && roleName.name().equals(ur.getRole().getName())
        );
        if (removed) {
            userRepository.saveAndFlush(user);
        }

        syncSupabaseRoles(user);
        return userMapper.toUserRolesResponse(user);
    }

    @Transactional
    public void assignDefaultRoleIfEmpty(User user) {
        if (user.getRoles() == null || user.getRoles().isEmpty()) {
            Role customerRole = roleService.getOrCreateRole(RoleName.CUSTOMER);
            UserRole userRole = new UserRole();
            userRole.setId(new UserRoleId(user.getId(), customerRole.getId()));
            userRole.setUser(user);
            userRole.setRole(customerRole);
            UserRole savedRole = userRoleRepository.saveAndFlush(userRole);
            user.getRoles().add(savedRole);
        }
    }

    @Transactional(readOnly = true)
    public Optional<UserRolesResponse> resolveRolesByIdentity(String supabaseUserId, String email) {
        Optional<User> userOpt = Optional.empty();
        if (supabaseUserId != null && !supabaseUserId.isBlank()) {
            userOpt = userRepository.findBySupabaseUserIdWithRoles(supabaseUserId);
            if (userOpt.isEmpty()) {
                try {
                    UUID uuid = UUID.fromString(supabaseUserId.trim());
                    userOpt = userRepository.findByIdWithRoles(uuid);
                } catch (IllegalArgumentException ignored) {
                    // Not a UUID; fall through to email lookup
                }
            }
        }
        if (userOpt.isEmpty() && email != null && !email.isBlank()) {
            userOpt = userRepository.findByEmailWithRoles(email);
        }
        return userOpt.map(user -> {
            if (user.getStatus() != UserStatus.ACTIVE) {
                return new UserRolesResponse(
                        user.getId().toString(),
                        user.getSupabaseUserId(),
                        user.getEmail(),
                        user.getStatus(),
                        Set.of()
                );
            }
            return userMapper.toUserRolesResponse(user);
        });
    }

    public void syncSupabaseRoles(User user) {
        if (user.getSupabaseUserId() == null || user.getSupabaseUserId().isBlank()) {
            return;
        }
        List<String> roles = new ArrayList<>(userMapper.extractRoleNames(user));
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("roles", roles);
        metadata.put("foodhub_user_id", user.getId().toString());
        try {
            supabaseAuthClient.updateUserAppMetadata(user.getSupabaseUserId(), metadata);
        } catch (RuntimeException ex) {
            log.warn("Supabase app_metadata sync deferred for user {}: {}", user.getId(), ex.getMessage());
        }
    }

    private UUID parseUuid(String raw, String fieldName) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid " + fieldName + " UUID: " + raw);
        }
    }
}
