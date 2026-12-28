package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;
import java.util.List;

/**
 * One user on one day.
 *
 * @param status null when nothing is recorded yet
 * @param otherHalf only with HALF_DAY: LEAVE or ABSENT; null on a weekend or a holiday
 * @param leave approved leave on this day
 * @param workMode null when the user did not work
 */
public record DayEntryResponse(UserSummary user, DayStatus status, DayStatus otherHalf,
        List<AttendanceCalendarResponse.DayLeave> leave, Instant checkInAt, Instant checkOutAt, WorkMode workMode,
        int lateMinutes) {
}
