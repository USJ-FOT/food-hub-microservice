package com.foodhub.userservice.dto.role;

import com.foodhub.userservice.entity.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserRolesResponse {
    private String userId;
    private String supabaseUserId;
    private String email;
    private UserStatus status;
    private Set<String> roles;
}
