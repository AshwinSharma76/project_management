package com.example.project_management_backend.feature.leave.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** The complete list for a department. Leave types that are left out use their default. */
public record LeaveLimitsRequest(@NotNull @Size(max = 100) List<@NotNull @Valid Item> limits) {

    /** @param daysPerYear null means unlimited; ignored when not allowed */
    public record Item(
            @NotNull Long leaveTypeId,
            @NotNull Boolean allowed,
            @DecimalMin("0") @DecimalMax("366") BigDecimal daysPerYear) {
    }
}
