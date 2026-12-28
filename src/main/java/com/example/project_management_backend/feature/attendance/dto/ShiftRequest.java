package com.example.project_management_backend.feature.attendance.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;

/**
 * @param graceMinutes arriving up to this many minutes after the start is not late
 * @param breakMinutes break that is part of the shift; when left out: 0 for a new shift, unchanged for another
 * @param halfDayBefore leaving earlier makes it half a day; when left out: two hours before the end for a new shift,
 *     unchanged for another
 */
public record ShiftRequest(@NotBlank @Size(max = 50) String name,
        @Schema(type = "string", example = "09:30") @NotNull LocalTime startTime,
        @Schema(type = "string", example = "18:30") @NotNull LocalTime endTime,
        @NotNull @Min(0) @Max(240) Integer graceMinutes,
        @Min(0) @Max(240) Integer breakMinutes,
        @Schema(type = "string", example = "16:30") LocalTime halfDayBefore) {

    public ShiftRequest {
        name = name == null ? null : name.trim();
    }
}
