package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/**
 * @param daysPresent days on which the user worked, half days included
 * @param halfDays how many of them were half days
 * @param workedMinutes sum of all days with a check-out
 */
public record MonthResponse(String month, long daysPresent, long halfDays, long daysFromHome, long daysLate, long workedMinutes,
        long breakMinutes, long overtimeMinutes, List<AttendanceResponse> days) {

    public static MonthResponse from(YearMonth month, List<AttendanceResponse> days) {
        long minutes = days.stream().map(AttendanceResponse::workedMinutes)
                .filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        return new MonthResponse(month.toString(), days.stream().filter(d -> d.status().isWorked()).count(),
                days.stream().filter(d -> d.status() == DayStatus.HALF_DAY).count(),
                days.stream().filter(d -> d.workMode() == WorkMode.HOME).count(),
                days.stream().filter(d -> d.lateMinutes() > 0).count(), minutes,
                days.stream().mapToLong(AttendanceResponse::breakMinutes).sum(),
                days.stream().mapToLong(AttendanceResponse::overtimeMinutes).sum(), days);
    }
}
