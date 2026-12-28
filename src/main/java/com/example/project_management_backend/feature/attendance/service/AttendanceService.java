package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceCalendarResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceDayRequest;
import com.example.project_management_backend.feature.attendance.dto.AttendanceResponse;
import com.example.project_management_backend.feature.attendance.dto.CorrectAttendanceRequest;
import com.example.project_management_backend.feature.attendance.dto.DayEntryResponse;
import com.example.project_management_backend.feature.attendance.dto.DayStats;
import com.example.project_management_backend.feature.attendance.dto.MonthResponse;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import java.time.LocalDate;
import java.time.YearMonth;

/** Single days. A whole month comes from {@link AttendanceSheetService}. */
public interface AttendanceService {

    /** @param month null for the current month */
    MonthResponse myMonth(YearMonth month);

    /**
     * Every day of a month with its status, including leave, holidays and days without an entry.
     *
     * @param userId null for yourself
     */
    AttendanceCalendarResponse calendar(YearMonth month, Long userId);

    /** Days of users below the own level. Without dates: today. */
    PageResponse<AttendanceResponse> list(LocalDate from, LocalDate to, Long userId, DayStatus status,
            WorkMode workMode, Boolean late, ListQuery query);

    /**
     * Every active user below the own level on one day, also those without an entry.
     *
     * @param date null for today
     * @param status only users with this status; null for all
     * @param notRecorded true for only the users about whom nothing is known yet
     */
    PageResponse<DayEntryResponse> day(LocalDate date, DayStatus status, boolean notRecorded, Long departmentId,
            ListQuery query);

    /** The numbers of {@link #day} for today. */
    DayStats today();

    /**
     * Writes one day by hand, also one that is not recorded yet.
     *
     * @return null when nothing is left to record for this day
     */
    AttendanceResponse setDay(AttendanceDayRequest request);

    AttendanceResponse correct(Long id, CorrectAttendanceRequest request);
}
