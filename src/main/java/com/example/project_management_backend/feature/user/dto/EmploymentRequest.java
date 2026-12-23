package com.example.project_management_backend.feature.user.dto;

import java.time.LocalDate;

/** Replaces all three values; one that is left out is removed. */
public record EmploymentRequest(Long departmentId, Long managerId, LocalDate joiningDate) {
}
