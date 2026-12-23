package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.project.enums.ProjectRole;
import jakarta.validation.constraints.NotNull;

/** @param role LEAD, MEMBER or VIEWER */
public record MemberRoleRequest(@NotNull ProjectRole role) {
}
