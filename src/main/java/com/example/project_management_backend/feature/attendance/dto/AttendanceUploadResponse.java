package com.example.project_management_backend.feature.attendance.dto;

/**
 * @param usersInSheet users with at least one line in the sheet
 * @param usersChanged users with at least one changed day
 * @param daysChanged days that were not recorded like this before; 0 when the same sheet comes twice
 */
public record AttendanceUploadResponse(String month, int usersInSheet, int usersChanged, int daysChanged) {
}
