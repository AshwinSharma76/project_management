package com.example.project_management_backend.feature.role.dto;

import jakarta.validation.constraints.NotNull;

public record RoleStatusRequest(@NotNull Boolean active) {
}
