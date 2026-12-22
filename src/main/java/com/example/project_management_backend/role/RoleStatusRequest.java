package com.example.project_management_backend.role;

import jakarta.validation.constraints.NotNull;

public record RoleStatusRequest(@NotNull Boolean active) {
}
