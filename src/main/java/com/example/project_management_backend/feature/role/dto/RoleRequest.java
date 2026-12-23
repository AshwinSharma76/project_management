package com.example.project_management_backend.feature.role.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RoleRequest(
        @NotBlank @Size(max = 50) String name,
        @Size(max = 255) String description,
        @NotNull @Min(1) Integer level) {

    public RoleRequest {
        name = name == null ? null : name.trim();
    }
}
