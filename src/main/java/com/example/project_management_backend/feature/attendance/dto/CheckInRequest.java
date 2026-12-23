package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.enums.WorkMode;

/** @param workMode when left out: OFFICE. Ignored when the user comes back from a break. */
public record CheckInRequest(WorkMode workMode) {
}
