package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.leave.enums.HalfDay;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** @param totals number of days per status */
public record AttendanceCalendarResponse(String month, UserSummary user, Map<DayStatus, Long> totals, List<Day> days) {

    /**
     * @param status null when it is not decided yet: today without an entry, the future, and days before joining
     * @param otherHalf only with HALF_DAY: LEAVE or ABSENT; null on a weekend or a holiday
     * @param holiday name of the holiday
     * @param leave approved leave on this day
     * @param workMode null when the user did not work
     */
    public record Day(LocalDate date, DayStatus status, DayStatus otherHalf, String holiday, List<DayLeave> leave, Instant checkInAt,
            Instant checkOutAt, WorkMode workMode, long breakMinutes, int lateMinutes, int overtimeMinutes) {
    }

    /** @param halfDay null for the whole day */
    public record DayLeave(Long id, String leaveType, HalfDay halfDay) {
    }
}
