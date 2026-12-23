package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.user.entity.User;
import java.time.Instant;

public record UserResponse(Long id, String fullName, String username, String email, RoleSummary role,
        boolean active, Instant createdAt, Instant updatedAt) {

    public record RoleSummary(Long id, String name, int level) {
    }

    public static UserResponse from(User u) {
        RoleSummary role = new RoleSummary(u.getRole().getId(), u.getRole().getName(), u.getRole().getLevel());
        return new UserResponse(u.getId(), u.getFullName(), u.getUsername(), u.getEmail(), role,
                u.isActive(), u.getCreatedAt(), u.getUpdatedAt());
    }
}
