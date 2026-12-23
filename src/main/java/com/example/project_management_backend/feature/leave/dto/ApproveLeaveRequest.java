package com.example.project_management_backend.feature.leave.dto;

import jakarta.validation.constraints.Size;

public record ApproveLeaveRequest(@Size(max = 500) String note) {
}
