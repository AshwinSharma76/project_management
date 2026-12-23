package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceCalendarResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceResponse;
import com.example.project_management_backend.feature.attendance.dto.CorrectAttendanceRequest;
import com.example.project_management_backend.feature.attendance.dto.MonthResponse;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import java.time.LocalDate;
import java.time.YearMonth;

/** Times always come from the server, so a wrong clock on a phone does not matter. */
public interface AttendanceService {

    AttendanceResponse checkIn(WorkMode workMode);

    AttendanceResponse checkOut();

    /** The day being worked on, or null before the check-in. */
    AttendanceResponse today();

    /** @param month null for the current month */
    MonthResponse myMonth(YearMonth month);

    /**
     * Every day of a month with its status, including leave, holidays and days without check-in.
     *
     * @param userId null for yourself
     */
    AttendanceCalendarResponse calendar(YearMonth month, Long userId);

    /** Days of users below the own level. Without dates: today. */
    PageResponse<AttendanceResponse> list(LocalDate from, LocalDate to, Long userId, WorkMode workMode, Boolean late,
            ListQuery query);

    AttendanceResponse correct(Long id, CorrectAttendanceRequest request);
}
