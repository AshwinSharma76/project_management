package com.example.project_management_backend.feature.user.dto;

import jakarta.validation.constraints.NotNull;

/** @param ignoreOpenWork true deactivates a user who still has tasks, projects or a team */
public record UserStatusRequest(@NotNull Boolean active, boolean ignoreOpenWork) {
}
