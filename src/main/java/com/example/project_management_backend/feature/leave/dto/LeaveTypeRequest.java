package com.example.project_management_backend.feature.leave.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * @param daysPerYear for departments without a limit of their own; null means unlimited
 * @param backdateDays how many days back a leave may start; default 0
 * @param active default true; an inactive type cannot be applied for
 */
public record LeaveTypeRequest(
        @NotBlank @Size(max = 50) String name,
        @NotNull Boolean paid,
        @DecimalMin("0") @DecimalMax("366") BigDecimal daysPerYear,
        @Min(0) @Max(365) Integer backdateDays,
        Boolean active) {

    public LeaveTypeRequest {
        name = name == null ? null : name.trim();
        backdateDays = backdateDays == null ? 0 : backdateDays;
        active = active == null || active;
    }
}
