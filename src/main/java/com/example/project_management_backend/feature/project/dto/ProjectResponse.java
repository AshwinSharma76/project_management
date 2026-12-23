package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import java.time.Instant;
import java.time.LocalDate;

public record ProjectResponse(Long id, String name, String description, Owner owner, LocalDate startDate,
        LocalDate endDate, ProjectStatus status, boolean archived, Instant createdAt, Instant updatedAt) {

    public record Owner(Long id, String fullName, String username) {
    }

    public static ProjectResponse from(Project p) {
        Owner owner = new Owner(p.getOwner().getId(), p.getOwner().getFullName(), p.getOwner().getUsername());
        return new ProjectResponse(p.getId(), p.getName(), p.getDescription(), owner, p.getStartDate(),
                p.getEndDate(), p.getStatus(), p.isArchived(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
