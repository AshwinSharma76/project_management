package com.example.project_management_backend.feature.user.dto;

import jakarta.validation.constraints.NotNull;
import java.util.Set;

/**
 * Everything that differs from the role. A permission in neither list follows the role.
 *
 * @param given permission ids this user has although the role may not
 * @param taken permission ids this user does not have although the role may
 */
public record UserAccessRequest(@NotNull Set<@NotNull Long> given, @NotNull Set<@NotNull Long> taken) {
}
