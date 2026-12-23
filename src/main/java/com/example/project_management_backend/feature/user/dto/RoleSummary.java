package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.role.entity.Role;

public record RoleSummary(Long id, String name, int level) {

    public static RoleSummary from(Role role) {
        return new RoleSummary(role.getId(), role.getName(), role.getLevel());
    }
}
