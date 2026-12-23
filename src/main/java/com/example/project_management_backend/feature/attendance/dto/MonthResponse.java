package com.example.project_management_backend.feature.attendance.dto;

import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/**
 * @param daysPresent days with a check-in
 * @param workedMinutes sum of all days with a check-out
 */
public record MonthResponse(String month, int daysPresent, long workedMinutes, List<AttendanceResponse> days) {

    public static MonthResponse from(YearMonth month, List<AttendanceResponse> days) {
        long minutes = days.stream().map(AttendanceResponse::workedMinutes)
                .filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        return new MonthResponse(month.toString(), days.size(), minutes, days);
    }
}
