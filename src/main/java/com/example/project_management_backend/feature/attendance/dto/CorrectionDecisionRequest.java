package com.example.project_management_backend.feature.attendance.dto;

import jakarta.validation.constraints.Size;

public record CorrectionDecisionRequest(@Size(max = 500) String note) {
}
