package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * @param status PRESENT, HALF_DAY, ABSENT, LEAVE or HOLIDAY. Only with the first two there are times and a work mode.
 * @param checkInAt the first check-in of the day; null when it is not known
 * @param checkOutAt the last check-out; null when it is not known
 * @param workedMinutes without the breaks; null without a check-out
 * @param breaks between check-in and check-out
 * @param shift planned times of this day; null for days recorded before there were shifts
 * @param lateMinutes 0 when the user was on time or within the grace time
 * @param overtimeMinutes work beyond the length of the shift without its planned break
 * @param correctedBy who last wrote this day; null when it was recorded by the user
 */
public record AttendanceResponse(Long id, UserSummary user, LocalDate date, DayStatus status, Instant checkInAt, Instant checkOutAt,
        Long workedMinutes, long breakMinutes, List<WorkBreak> breaks, WorkMode workMode, ShiftTimes shift,
        int lateMinutes, int overtimeMinutes, UserSummary correctedBy) {

    public record ShiftTimes(String name, Instant startAt, Instant endAt) {
    }

    public static AttendanceResponse from(Attendance a) {
        boolean worked = a.isWorked();
        Long minutes = !worked || a.getCheckOutAt() == null ? null
                : Duration.between(a.getCheckInAt(), a.getCheckOutAt()).minus(a.breakTime()).toMinutes();
        return new AttendanceResponse(a.getId(), UserSummary.from(a.getUser()), a.getWorkDate(), a.getStatus(),
                worked ? a.getCheckInAt() : null, worked ? a.getCheckOutAt() : null, minutes,
                worked ? a.breakTime().toMinutes() : 0, worked ? List.copyOf(a.getBreaks()) : List.of(),
                worked ? a.getWorkMode() : null,
                a.getShiftStartAt() == null ? null
                        : new ShiftTimes(a.getShiftName(), a.getShiftStartAt(), a.getShiftEndAt()),
                a.getLateMinutes(), a.getOvertimeMinutes(), UserSummary.from(a.getCorrectedBy()));
    }
}
