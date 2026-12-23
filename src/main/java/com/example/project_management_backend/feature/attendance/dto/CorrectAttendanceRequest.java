package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * A time that is left out stays as it is.
 *
 * @param breaks all breaks of the day; when left out, the recorded ones between check-in and check-out stay
 */
public record CorrectAttendanceRequest(Instant checkInAt, Instant checkOutAt,
        @Size(max = 20) List<@NotNull @Valid WorkBreak> breaks) {
}
