package com.example.project_management_backend.feature.role.dto;

import jakarta.validation.constraints.NotNull;
import java.util.Set;

/** @param permissionIds all permissions of the role afterwards; may be empty */
public record SetPermissionsRequest(@NotNull Set<@NotNull Long> permissionIds) {
}
