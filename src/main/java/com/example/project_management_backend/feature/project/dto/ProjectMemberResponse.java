package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.user.entity.User;
import java.time.Instant;

/**
 * @param role system role
 * @param projectRole role in this project
 */
public record ProjectMemberResponse(
        Long userId, String fullName, String username, String role, ProjectRole projectRole, boolean active,
        Instant addedAt) {

    public static ProjectMemberResponse from(ProjectMember m) {
        User u = m.getUser();
        return new ProjectMemberResponse(
                u.getId(), u.getFullName(), u.getPublicUsername(), u.getRole().getName(), m.getMemberRole(),
                u.isActive(), m.getAddedAt());
    }
}
