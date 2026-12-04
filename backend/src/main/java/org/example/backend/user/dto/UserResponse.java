package org.example.backend.user.dto;


import org.example.backend.user.enums.Role;
import org.example.backend.user.enums.UserStatus;
import org.example.backend.user.model.User;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id, String email, String fullName, Role role, UserStatus status, Instant createdAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(),
                user.getRole(), user.getStatus(), user.getCreatedAt());
    }
}