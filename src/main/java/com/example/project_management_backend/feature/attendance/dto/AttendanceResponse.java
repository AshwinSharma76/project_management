package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

/**
 * @param checkOutAt null while the user is still working, or forgot to check out
 * @param workedMinutes null without a check-out
 * @param correctedBy null while the times are as recorded
 */
public record AttendanceResponse(Long id, UserSummary user, LocalDate date, Instant checkInAt, Instant checkOutAt,
        Long workedMinutes, UserSummary correctedBy) {

    public static AttendanceResponse from(Attendance a) {
        Long minutes = a.getCheckOutAt() == null ? null
                : Duration.between(a.getCheckInAt(), a.getCheckOutAt()).toMinutes();
        return new AttendanceResponse(a.getId(), UserSummary.from(a.getUser()), a.getWorkDate(), a.getCheckInAt(),
                a.getCheckOutAt(), minutes, UserSummary.from(a.getCorrectedBy()));
    }
}
