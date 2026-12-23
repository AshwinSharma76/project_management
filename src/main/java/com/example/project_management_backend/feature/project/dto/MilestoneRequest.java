package com.example.project_management_backend.feature.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record MilestoneRequest(@NotBlank @Size(max = 100) String name, @Size(max = 2000) String description,
        LocalDate dueDate) {
    public MilestoneRequest {
        name = name == null ? null : name.trim();
    }
}
