package com.example.project_management_backend.feature.attendance.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceCalendarResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceResponse;
import com.example.project_management_backend.feature.attendance.dto.CheckInRequest;
import com.example.project_management_backend.feature.attendance.dto.CorrectAttendanceRequest;
import com.example.project_management_backend.feature.attendance.dto.MonthResponse;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.attendance.service.AttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Attendance", description = "Check in, check out and working hours")
@RestController
@RequestMapping("/api/v1/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    @Operation(summary = "Start your working day, or come back from a break: the time since the last check-out "
            + "is then a break. With the time of the server. The body with workMode OFFICE or HOME is optional and "
            + "only counts for the first check-in of the day.")
    @PostMapping("/check-in")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AttendanceResponse> checkIn(
            @Valid @RequestBody(required = false) CheckInRequest request) {
        return ApiResponse.success("Checked in", attendanceService.checkIn(
                request == null || request.workMode() == null ? WorkMode.OFFICE : request.workMode()));
    }

    @Operation(summary = "Start a break or end your working day, up to 16 hours after the last check-in")
    @PostMapping("/check-out")
    public ApiResponse<AttendanceResponse> checkOut() {
        return ApiResponse.success("Checked out", attendanceService.checkOut());
    }

    @Operation(summary = "Your current day; data is null before the check-in")
    @GetMapping("/today")
    public ApiResponse<AttendanceResponse> today() {
        return ApiResponse.success("Attendance fetched", attendanceService.today());
    }

    @Operation(summary = "Your attendance of one month with totals")
    @GetMapping("/my")
    public ApiResponse<MonthResponse> myMonth(
            @Parameter(schema = @Schema(type = "string", example = "2026-12"))
            @RequestParam(name = "month", required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return ApiResponse.success("Attendance fetched", attendanceService.myMonth(month));
    }

    @Operation(summary = "Every day of a month: present, half day, leave, holiday, weekend or absent. "
            + "With userId: somebody below your level.")
    @GetMapping("/calendar")
    public ApiResponse<AttendanceCalendarResponse> calendar(
            @Parameter(schema = @Schema(type = "string", example = "2026-12"))
            @RequestParam(name = "month", required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @RequestParam(name = "userId", required = false) Long userId) {
        return ApiResponse.success("Attendance fetched", attendanceService.calendar(month, userId));
    }

    @Operation(summary = "Attendance of users below your level, newest day first. Without dates: today. "
            + "Search looks in full name and username. Sort: date, user, checkInAt, checkOutAt, "
            + "lateMinutes, overtimeMinutes.")
    @GetMapping
    public ApiResponse<PageResponse<AttendanceResponse>> list(
            @RequestParam(name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "userId", required = false) Long userId,
            @RequestParam(name = "workMode", required = false) WorkMode workMode,
            @RequestParam(name = "late", required = false) Boolean late,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Attendance fetched",
                attendanceService.list(from, to, userId, workMode, late, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Correct the times and breaks of a day, for example after a forgotten check-out")
    @PatchMapping("/{id}")
    public ApiResponse<AttendanceResponse> correct(
            @PathVariable("id") Long id, @Valid @RequestBody CorrectAttendanceRequest request) {
        return ApiResponse.success("Attendance corrected", attendanceService.correct(id, request));
    }
}
