package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * @param ownerId when left out: you on create, unchanged on update
 * @param status when left out: PLANNED on create, unchanged on update
 */
public record ProjectRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 2000) String description,
        Long ownerId,
        LocalDate startDate,
        LocalDate endDate,
        ProjectStatus status) {

    public ProjectRequest {
        name = name == null ? null : name.trim();
    }
}
