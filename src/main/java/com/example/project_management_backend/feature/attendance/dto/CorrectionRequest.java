package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A time that is left out stays as it was recorded.
 *
 * @param workMode when left out: as recorded, or OFFICE for a day without check-in
 */
public record CorrectionRequest(@NotNull LocalDate date, Instant checkInAt, Instant checkOutAt, WorkMode workMode,
        @NotBlank @Size(max = 500) String reason) {
}
