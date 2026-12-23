package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A time that is left out stays as it was recorded.
 *
 * @param breaks all breaks of the day; when left out, the recorded ones between check-in and check-out stay
 * @param workMode when left out: as recorded, or OFFICE for a day without check-in
 */
public record CorrectionRequest(@NotNull LocalDate date, Instant checkInAt, Instant checkOutAt,
        @Size(max = 20) List<@NotNull @Valid WorkBreak> breaks, WorkMode workMode,
        @NotBlank @Size(max = 500) String reason) {
}
