package com.foodhub.userservice.service;

import com.foodhub.userservice.dto.UserResponse;
import com.foodhub.userservice.dto.role.RoleResponse;
import com.foodhub.userservice.dto.role.UserRolesResponse;
import com.foodhub.userservice.entity.Role;
import com.foodhub.userservice.entity.User;
import com.foodhub.userservice.entity.UserRole;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class UserMapper {

    public UserResponse toUserResponse(User user) {
        return new UserResponse(
                user.getId() != null ? user.getId().toString() : null,
                user.getSupabaseUserId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhone(),
                user.getStatus(),
                extractRoleNames(user),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    public UserRolesResponse toUserRolesResponse(User user) {
        return new UserRolesResponse(
                user.getId() != null ? user.getId().toString() : null,
                user.getSupabaseUserId(),
                user.getEmail(),
                user.getStatus(),
                extractRoleNames(user)
        );
    }

    public RoleResponse toRoleResponse(Role role) {
        return new RoleResponse(
                role.getId() != null ? role.getId().toString() : null,
                role.getName(),
                role.getDescription()
        );
    }

    public Set<String> extractRoleNames(User user) {
        if (user.getRoles() == null || user.getRoles().isEmpty()) {
            return Set.of();
        }
        return user.getRoles().stream()
                .map(UserRole::getRole)
                .filter(role -> role != null && role.getName() != null)
                .map(Role::getName)
                .sorted()
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
