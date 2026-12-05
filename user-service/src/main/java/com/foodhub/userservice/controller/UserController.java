package com.foodhub.userservice.controller;

import com.foodhub.userservice.config.SupabaseProperties;
import com.foodhub.userservice.dto.UserCreateRequest;
import com.foodhub.userservice.dto.UserResponse;
import com.foodhub.userservice.dto.UserStatusUpdateRequest;
import com.foodhub.userservice.dto.UserUpdateRequest;
import com.foodhub.userservice.dto.role.AssignRoleRequest;
import com.foodhub.userservice.dto.role.UserRolesResponse;
import com.foodhub.userservice.entity.RoleName;
import com.foodhub.userservice.exception.ResourceNotFoundException;
import com.foodhub.userservice.service.UserRoleService;
import com.foodhub.userservice.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@Tag(name = "User Controller", description = "Endpoints for managing FoodHub users, statuses, and RBAC roles")
public class UserController {

    private final UserService userService;
    private final UserRoleService userRoleService;
    private final SupabaseProperties supabaseProperties;

    public UserController(
            UserService userService,
            UserRoleService userRoleService,
            SupabaseProperties supabaseProperties
    ) {
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.supabaseProperties = supabaseProperties;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a new user (Admin)", description = "Creates a user account with the default CUSTOMER role")
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody UserCreateRequest request) {
        UserResponse response = userService.createUser(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'RESTAURANT_MANAGER')")
    @Operation(summary = "Get all users", description = "Retrieves a list of all registered users and their roles")
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        return ResponseEntity.ok(userService.getAllUsers());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @userSecurityService.isOwner(#id, authentication)")
    @Operation(summary = "Get user by ID", description = "Retrieves a user profile by unique user ID")
    public ResponseEntity<UserResponse> getUserById(@PathVariable String id) {
        return ResponseEntity.ok(userService.getUserById(id));
    }

    @GetMapping("/email/{email}")
    @PreAuthorize("hasRole('ADMIN') or @userSecurityService.isMatchingEmail(#email, authentication)")
    @Operation(summary = "Get user by email", description = "Retrieves a user profile by email address")
    public ResponseEntity<UserResponse> getUserByEmail(@PathVariable String email) {
        return ResponseEntity.ok(userService.getUserByEmail(email));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @userSecurityService.isOwner(#id, authentication)")
    @Operation(summary = "Update user profile", description = "Updates details of an existing user by ID")
    public ResponseEntity<UserResponse> updateUser(
            @PathVariable String id,
            @Valid @RequestBody UserUpdateRequest request) {
        return ResponseEntity.ok(userService.updateUser(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update user status", description = "Activates, deactivates, or suspends a user account")
    public ResponseEntity<UserResponse> updateUserStatus(
            @PathVariable String id,
            @Valid @RequestBody UserStatusUpdateRequest request) {
        return ResponseEntity.ok(userService.updateUserStatus(id, request.getStatus()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete user", description = "Deletes a user account by ID")
    public ResponseEntity<Void> deleteUser(@PathVariable String id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN') or @userSecurityService.isOwner(#id, authentication)")
    @Operation(summary = "Get user roles", description = "Retrieves all roles assigned to a user")
    public ResponseEntity<UserRolesResponse> getUserRoles(@PathVariable String id) {
        return ResponseEntity.ok(userRoleService.getUserRoles(id));
    }

    @PostMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Assign role to user", description = "Assigns a FoodHub RBAC role to the user and syncs Supabase metadata")
    public ResponseEntity<UserRolesResponse> assignRole(
            @PathVariable String id,
            @Valid @RequestBody AssignRoleRequest request) {
        RoleName roleName = RoleName.fromString(request.getRoleName());
        return ResponseEntity.ok(userRoleService.assignRole(id, roleName));
    }

    @DeleteMapping("/{id}/roles/{roleName}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Revoke role from user", description = "Revokes a FoodHub RBAC role from the user and syncs Supabase metadata")
    public ResponseEntity<UserRolesResponse> revokeRole(
            @PathVariable String id,
            @PathVariable String roleName) {
        RoleName parsed = RoleName.fromString(roleName);
        return ResponseEntity.ok(userRoleService.revokeRole(id, parsed));
    }

    @GetMapping("/internal/roles")
    @PreAuthorize("hasAnyRole('INTERNAL_GATEWAY', 'ADMIN')")
    @Operation(summary = "Resolve user roles (Internal Gateway)", description = "Internal endpoint used by API Gateway to resolve roles when absent in JWT claims")
    public ResponseEntity<UserRolesResponse> resolveRolesInternal(
            @RequestParam(required = false) String supabaseUserId,
            @RequestParam(required = false) String email) {
        if ((supabaseUserId == null || supabaseUserId.isBlank()) && (email == null || email.isBlank())) {
            throw new IllegalArgumentException("Either supabaseUserId or email must be provided");
        }
        return userRoleService.resolveRolesByIdentity(supabaseUserId, email)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResourceNotFoundException("User not found for supplied identity"));
    }

    @GetMapping("/internal/jwt-config")
    @PreAuthorize("hasAnyRole('INTERNAL_GATEWAY', 'ADMIN')")
    @Operation(summary = "Get Supabase JWT verification config (Internal Gateway)", description = "Internal endpoint used by API Gateway to discover JWKS URI and issuer when not configured locally")
    public ResponseEntity<InternalJwtConfigResponse> getInternalJwtConfig() {
        return ResponseEntity.ok(new InternalJwtConfigResponse(
                supabaseProperties.resolveJwksUri(),
                supabaseProperties.resolveIssuer()
        ));
    }

    public record InternalJwtConfigResponse(String jwksUri, String issuer) {
    }
}
