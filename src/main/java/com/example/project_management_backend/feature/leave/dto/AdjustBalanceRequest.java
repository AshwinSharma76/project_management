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
 * @param days added to the balance, or taken away when negative
 * @param year null for the current leave year
 */
public record AdjustBalanceRequest(
        @NotNull Long leaveTypeId,
        @NotNull @DecimalMin("-366") @DecimalMax("366") BigDecimal days,
        @Min(2000) @Max(2100) Integer year,
        @NotBlank @Size(max = 500) String reason) {
}
