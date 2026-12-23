package com.example.project_management_backend.feature.auth.dto;

import com.example.project_management_backend.feature.permission.entity.Permission;
import com.example.project_management_backend.feature.user.entity.User;
import java.util.List;

public record MeResponse(
        Long id, String fullName, String username, String email, String role, int level, List<String> permissions) {

    public static MeResponse from(User user) {
        return new MeResponse(user.getId(), user.getFullName(), user.getUsername(), user.getEmail(),
                user.getRole().getName(), user.getRole().getLevel(),
                user.getRole().getPermissions().stream().map(Permission::getCode).sorted().toList());
    }
}
