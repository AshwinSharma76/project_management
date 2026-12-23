package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.entity.Shift;

public record ShiftSummary(Long id, String name) {

    /** @param shift null when the default shift applies */
    public static ShiftSummary from(Shift shift) {
        return shift == null ? null : new ShiftSummary(shift.getId(), shift.getName());
    }
}
