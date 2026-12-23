package com.example.project_management_backend.feature.department.dto;

import jakarta.validation.constraints.NotNull;

public record DepartmentStatusRequest(@NotNull Boolean active) {
}
