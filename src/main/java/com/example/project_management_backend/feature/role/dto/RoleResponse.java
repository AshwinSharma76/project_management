package com.example.project_management_backend.feature.role.dto;

import com.example.project_management_backend.feature.role.entity.Role;
import java.time.Instant;

public record RoleResponse(
        Long id, String name, String description, int level, boolean active, Instant createdAt, Instant updatedAt) {

    public static RoleResponse from(Role r) {
        return new RoleResponse(r.getId(), r.getName(), r.getDescription(), r.getLevel(), r.isActive(),
                r.getCreatedAt(), r.getUpdatedAt());
    }
}
