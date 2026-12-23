package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.leave.enums.LeaveStatus;

/** @param slots number of half days */
public record LeaveUsage(Long leaveTypeId, LeaveStatus status, long slots) {
}
