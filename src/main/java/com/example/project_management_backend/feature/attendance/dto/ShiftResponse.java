package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.entity.Shift;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalTime;

/**
 * @param endsNextDay the end is after midnight
 * @param halfDayBefore leaving earlier makes it half a day
 * @param defaultShift used for everybody without a shift of their own
 */
public record ShiftResponse(Long id, String name,
        @Schema(type = "string", example = "09:30:00") LocalTime startTime,
        @Schema(type = "string", example = "18:30:00") LocalTime endTime, boolean endsNextDay, int graceMinutes,
        int breakMinutes, @Schema(type = "string", example = "16:30:00") LocalTime halfDayBefore, boolean defaultShift, boolean active, Instant createdAt, Instant updatedAt) {

    public static ShiftResponse from(Shift s) {
        return new ShiftResponse(s.getId(), s.getName(), s.getStartTime(), s.getEndTime(), s.endsNextDay(),
                s.getGraceMinutes(), s.getBreakMinutes(), s.halfDayBefore(), s.isDefaultShift(), s.isActive(),
                s.getCreatedAt(), s.getUpdatedAt());
    }
}
