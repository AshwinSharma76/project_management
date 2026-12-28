package com.example.project_management_backend.feature.attendance.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceCalendarResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceDayRequest;
import com.example.project_management_backend.feature.attendance.dto.AttendanceFile;
import com.example.project_management_backend.feature.attendance.dto.AttendanceResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceUploadResponse;
import com.example.project_management_backend.feature.attendance.dto.CorrectAttendanceRequest;
import com.example.project_management_backend.feature.attendance.dto.DayEntryResponse;
import com.example.project_management_backend.feature.attendance.dto.MonthResponse;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.attendance.service.AttendanceService;
import com.example.project_management_backend.feature.attendance.service.AttendanceSheetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Attendance", description = "Days, monthly Excel sheet and working hours")
@RestController
@RequestMapping("/api/v1/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final AttendanceService attendanceService;
    private final AttendanceSheetService sheetService;

    @Operation(summary = "Excel file for a month with your active users below your level and everything that is already "
            + "known. Fill it in and upload it. Without a month: the current one.")
    @GetMapping(value = "/template")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "The file",
            content = @Content(mediaType = XLSX, schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> template(
            @Parameter(schema = @Schema(type = "string", example = "2026-12"))
            @RequestParam(name = "month", required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @RequestParam(name = "departmentId", required = false) Long departmentId) {
        AttendanceFile file = sheetService.template(month, departmentId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.name()).build().toString())
                .body(file.content());
    }

    @Operation(summary = "Upload the filled in template of a month. With a mistake nothing is saved, and errors has a "
            + "message for each wrong cell. Empty cells change nothing.")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AttendanceUploadResponse> upload(@RequestPart("file") MultipartFile file) throws IOException {
        try (InputStream content = file.getInputStream()) {
            return ApiResponse.success("Attendance uploaded", sheetService.upload(content));
        }
    }

    @Operation(summary = "Who is present, on leave, absent or not recorded yet on one day: every active user below your "
            + "level. Without a date: today. Search looks in full name and username. "
            + "Sort: user, status, checkInAt, lateMinutes.")
    @GetMapping("/day")
    public ApiResponse<PageResponse<DayEntryResponse>> day(
            @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "status", required = false) DayStatus status,
            @RequestParam(name = "notRecorded", defaultValue = "false") boolean notRecorded,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Attendance fetched", attendanceService.day(date, status, notRecorded,
                departmentId, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Write one day of a user by hand, also a day that is not recorded yet. Without a status the "
            + "day goes back to what its times, the calendar and approved leave say; data is null when nothing is left.")
    @PutMapping("/days")
    public ApiResponse<AttendanceResponse> setDay(@Valid @RequestBody AttendanceDayRequest request) {
        return ApiResponse.success("Attendance saved", attendanceService.setDay(request));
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
            @RequestParam(name = "status", required = false) DayStatus status,
            @RequestParam(name = "workMode", required = false) WorkMode workMode,
            @RequestParam(name = "late", required = false) Boolean late,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Attendance fetched",
                attendanceService.list(from, to, userId, status, workMode, late,
                        new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Correct the times and breaks of a day, for example after a forgotten check-out")
    @PatchMapping("/{id}")
    public ApiResponse<AttendanceResponse> correct(
            @PathVariable("id") Long id, @Valid @RequestBody CorrectAttendanceRequest request) {
        return ApiResponse.success("Attendance corrected", attendanceService.correct(id, request));
    }
}
