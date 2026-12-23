package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.project.enums.ProjectRole;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** @param role LEAD, MEMBER or VIEWER for all of them; when left out: MEMBER */
public record AddMembersRequest(@NotEmpty @Size(max = 100) Set<@NotNull Long> userIds, ProjectRole role) {
    public AddMembersRequest {
        role = role == null ? ProjectRole.MEMBER : role;
    }
}
