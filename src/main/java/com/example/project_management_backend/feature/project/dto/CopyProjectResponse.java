package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.util.List;

/** @param skippedMembers people of the old team who are not active or not below your level */
public record CopyProjectResponse(ProjectResponse project, int milestones, int tasks, int members,
        List<UserSummary> skippedMembers) {
}
