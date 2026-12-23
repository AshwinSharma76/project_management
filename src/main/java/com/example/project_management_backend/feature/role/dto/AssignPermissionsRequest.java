package com.example.project_management_backend.feature.role.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Set;

public record AssignPermissionsRequest(@NotEmpty Set<@NotNull Long> permissionIds) {
}
