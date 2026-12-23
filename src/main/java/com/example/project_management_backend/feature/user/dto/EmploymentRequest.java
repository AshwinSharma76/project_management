package com.example.project_management_backend.feature.user.dto;

import java.time.LocalDate;

/**
 * Replaces all values; one that is left out is removed.
 *
 * @param shiftId when left out the default shift applies
 */
public record EmploymentRequest(Long departmentId, Long managerId, LocalDate joiningDate, Long shiftId) {
}
