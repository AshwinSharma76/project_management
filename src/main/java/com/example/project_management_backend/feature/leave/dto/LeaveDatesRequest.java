package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.leave.enums.HalfDay;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** @param halfDay only when both dates are the same; null for whole days */
public record LeaveDatesRequest(@NotNull Long leaveTypeId, @NotNull LocalDate startDate, @NotNull LocalDate endDate,
        HalfDay halfDay) {
}
