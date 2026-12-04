package com.foodhub.userservice.dto;

import com.foodhub.userservice.entity.UserStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class UserStatusUpdateRequest {
    @NotNull(message = "Status is required")
    private UserStatus status;
}
