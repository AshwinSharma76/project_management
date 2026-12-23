package com.example.project_management_backend.feature.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * @param ownerId when left out: you
 * @param startDate moves all dates by the same number of days; when left out the copy has no dates
 * @param includeMembers when left out: true
 * @param includeTasks when left out: true
 */
public record CopyProjectRequest(@NotBlank @Size(max = 100) String name, Long ownerId, LocalDate startDate,
        Boolean includeMembers, Boolean includeTasks) {
    public CopyProjectRequest {
        name = name == null ? null : name.trim();
        includeMembers = includeMembers == null || includeMembers;
        includeTasks = includeTasks == null || includeTasks;
    }
}
