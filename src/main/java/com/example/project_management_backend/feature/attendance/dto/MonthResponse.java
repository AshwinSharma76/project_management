package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/**
 * @param daysPresent days with a check-in
 * @param workedMinutes sum of all days with a check-out
 */
public record MonthResponse(String month, int daysPresent, long daysFromHome, long daysLate, long workedMinutes,
        long breakMinutes, long overtimeMinutes, List<AttendanceResponse> days) {

    public static MonthResponse from(YearMonth month, List<AttendanceResponse> days) {
        long minutes = days.stream().map(AttendanceResponse::workedMinutes)
                .filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        return new MonthResponse(month.toString(), days.size(),
                days.stream().filter(d -> d.workMode() == WorkMode.HOME).count(),
                days.stream().filter(d -> d.lateMinutes() > 0).count(), minutes,
                days.stream().mapToLong(AttendanceResponse::breakMinutes).sum(),
                days.stream().mapToLong(AttendanceResponse::overtimeMinutes).sum(), days);
    }
}
