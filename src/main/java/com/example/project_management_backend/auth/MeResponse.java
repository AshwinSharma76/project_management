package com.example.project_management_backend.auth;

import com.example.project_management_backend.permission.Permission;
import com.example.project_management_backend.user.User;
import java.util.List;

public record MeResponse(
        Long id, String fullName, String username, String email, String role, int level, List<String> permissions) {

    static MeResponse from(User user) {
        return new MeResponse(user.getId(), user.getFullName(), user.getUsername(), user.getEmail(),
                user.getRole().getName(), user.getRole().getLevel(),
                user.getRole().getPermissions().stream().map(Permission::getCode).sorted().toList());
    }
}
