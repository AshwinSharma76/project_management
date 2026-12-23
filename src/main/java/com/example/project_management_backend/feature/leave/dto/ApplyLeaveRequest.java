package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.leave.enums.HalfDay;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** @param halfDay only when both dates are the same; null for whole days */
public record ApplyLeaveRequest(@NotNull Long leaveTypeId, @NotNull LocalDate startDate, @NotNull LocalDate endDate,
        HalfDay halfDay, @NotBlank @Size(max = 500) String reason) {

    public LeaveDatesRequest dates() {
        return new LeaveDatesRequest(leaveTypeId, startDate, endDate, halfDay);
    }
}
