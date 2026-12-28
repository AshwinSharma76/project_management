package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Replaces what is recorded about one day.
 *
 * @param status PRESENT, HALF_DAY, ABSENT, LEAVE or HOLIDAY. When left out, the day goes back to what follows from
 *     its times, the calendar and approved leave.
 * @param workMode when left out: as recorded, or OFFICE
 * @param checkInAt null when it is not known; only with PRESENT and HALF_DAY, like checkOutAt
 * @param breaks all breaks of the day; when left out, the recorded ones between check-in and check-out stay
 */
public record AttendanceDayRequest(@NotNull Long userId, @NotNull LocalDate date, DayStatus status,
        WorkMode workMode, Instant checkInAt, Instant checkOutAt,
        @Size(max = 20) List<@NotNull @Valid WorkBreak> breaks) {
}
