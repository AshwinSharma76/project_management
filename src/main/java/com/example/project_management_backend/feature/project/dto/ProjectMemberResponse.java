package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.user.entity.User;
import java.time.Instant;

public record ProjectMemberResponse(
        Long userId, String fullName, String username, String role, boolean active, Instant addedAt) {

    public static ProjectMemberResponse from(ProjectMember m) {
        User u = m.getUser();
        return new ProjectMemberResponse(
                u.getId(), u.getFullName(), u.getUsername(), u.getRole().getName(), u.isActive(), m.getAddedAt());
    }
}
