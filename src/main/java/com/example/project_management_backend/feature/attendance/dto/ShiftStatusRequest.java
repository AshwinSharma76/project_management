package com.example.project_management_backend.feature.attendance.dto;

import jakarta.validation.constraints.NotNull;

public record ShiftStatusRequest(@NotNull Boolean active) {
}
