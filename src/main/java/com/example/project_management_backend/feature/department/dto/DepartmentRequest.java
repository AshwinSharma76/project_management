package com.example.project_management_backend.feature.department.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DepartmentRequest(@NotBlank @Size(max = 100) String name) {

    public DepartmentRequest {
        name = name == null ? null : name.trim();
    }
}
