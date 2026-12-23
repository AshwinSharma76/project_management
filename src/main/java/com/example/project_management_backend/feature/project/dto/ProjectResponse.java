package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import java.time.Instant;
import java.time.LocalDate;

/** @param myRole your role in this project; null when you see it only through PROJECT_VIEW_ALL */
public record ProjectResponse(Long id, String name, String description, Owner owner, LocalDate startDate,
        LocalDate endDate, ProjectStatus status, boolean archived, ProjectRole myRole, Instant createdAt,
        Instant updatedAt) {

    public record Owner(Long id, String fullName, String username) {
    }

    public static ProjectResponse from(Project p, ProjectRole myRole) {
        Owner owner = new Owner(p.getOwner().getId(), p.getOwner().getFullName(), p.getOwner().getPublicUsername());
        return new ProjectResponse(p.getId(), p.getName(), p.getDescription(), owner, p.getStartDate(),
                p.getEndDate(), p.getStatus(), p.isArchived(), myRole, p.getCreatedAt(), p.getUpdatedAt());
    }
}
