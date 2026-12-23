package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * @param checkInAt the first check-in of the day
 * @param checkOutAt the last check-out; null while the user is still working, or forgot to check out
 * @param workedMinutes without the breaks; null without a check-out
 * @param breaks finished breaks, each from a check-out to the next check-in
 * @param shift planned times of this day; null for days recorded before there were shifts
 * @param lateMinutes 0 when the user was on time or within the grace time
 * @param overtimeMinutes work beyond the length of the shift without its planned break
 * @param correctedBy null while the times are as recorded
 */
public record AttendanceResponse(Long id, UserSummary user, LocalDate date, Instant checkInAt, Instant checkOutAt,
        Long workedMinutes, long breakMinutes, List<WorkBreak> breaks, WorkMode workMode, ShiftTimes shift,
        int lateMinutes, int overtimeMinutes, UserSummary correctedBy) {

    public record ShiftTimes(String name, Instant startAt, Instant endAt) {
    }

    public static AttendanceResponse from(Attendance a) {
        Long minutes = a.getCheckOutAt() == null ? null
                : Duration.between(a.getCheckInAt(), a.getCheckOutAt()).minus(a.breakTime()).toMinutes();
        return new AttendanceResponse(a.getId(), UserSummary.from(a.getUser()), a.getWorkDate(), a.getCheckInAt(),
                a.getCheckOutAt(), minutes, a.breakTime().toMinutes(), List.copyOf(a.getBreaks()), a.getWorkMode(),
                a.getShiftStartAt() == null ? null
                        : new ShiftTimes(a.getShiftName(), a.getShiftStartAt(), a.getShiftEndAt()),
                a.getLateMinutes(), a.getOvertimeMinutes(), UserSummary.from(a.getCorrectedBy()));
    }
}
