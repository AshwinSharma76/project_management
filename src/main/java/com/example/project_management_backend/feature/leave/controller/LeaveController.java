package com.example.project_management_backend.feature.leave.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.leave.dto.AbsenceResponse;
import com.example.project_management_backend.feature.leave.dto.ApplyLeaveRequest;
import com.example.project_management_backend.feature.leave.dto.ApproveLeaveRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveDatesRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveDetailsResponse;
import com.example.project_management_backend.feature.leave.dto.LeavePreviewResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveResponse;
import com.example.project_management_backend.feature.leave.dto.RejectLeaveRequest;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import com.example.project_management_backend.feature.leave.service.LeaveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.List;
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

@Tag(name = "Leave", description = "Apply for leave, decide on it and see who is away")
@RestController
@RequestMapping("/api/v1/leaves")
@RequiredArgsConstructor
public class LeaveController {

    private final LeaveService leaveService;

    @Operation(summary = "What a leave would cost, with all checks but without saving it")
    @PostMapping("/preview")
    public ApiResponse<LeavePreviewResponse> preview(@Valid @RequestBody LeaveDatesRequest request) {
        return ApiResponse.success("Leave can be requested", leaveService.preview(request));
    }

    @Operation(summary = "Apply for leave. Weekends and holidays are not counted.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<LeaveResponse> apply(@Valid @RequestBody ApplyLeaveRequest request) {
        return ApiResponse.success("Leave requested", leaveService.apply(request));
    }

    @Operation(summary = "Your leave, newest first. Search looks in reason and leave type. "
            + "Sort: createdAt, startDate, endDate, days, status, leaveType.")
    @GetMapping("/my")
    public ApiResponse<PageResponse<LeaveResponse>> mine(
            @RequestParam(name = "status", required = false) LeaveStatus status,
            @RequestParam(name = "leaveTypeId", required = false) Long leaveTypeId,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Leave fetched",
                leaveService.mine(status, leaveTypeId, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Leave of the users you decide on, newest first. The dates match every overlapping leave. "
            + "Search looks in full name, username and reason. "
            + "Sort: createdAt, startDate, endDate, days, status, leaveType, user.")
    @GetMapping
    public ApiResponse<PageResponse<LeaveResponse>> team(
            @RequestParam(name = "status", required = false) LeaveStatus status,
            @RequestParam(name = "userId", required = false) Long userId,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "leaveTypeId", required = false) Long leaveTypeId,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Leave fetched",
                leaveService.team(status, userId, departmentId, leaveTypeId, from, to,
                        new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Who of your department and team is away. Without dates: the current month.")
    @GetMapping("/calendar")
    public ApiResponse<List<AbsenceResponse>> calendar(
            @RequestParam(name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.success("Leave calendar fetched", leaveService.calendar(from, to));
    }

    @Operation(summary = "One leave. Whoever decides on it also sees colleagues away and tasks due at that time.")
    @GetMapping("/{id}")
    public ApiResponse<LeaveDetailsResponse> get(@PathVariable("id") Long id) {
        return ApiResponse.success("Leave fetched", leaveService.get(id));
    }

    @Operation(summary = "Cancel your leave before it starts. Administrators can cancel leave at any time.")
    @PatchMapping("/{id}/cancel")
    public ApiResponse<LeaveResponse> cancel(@PathVariable("id") Long id) {
        return ApiResponse.success("Leave cancelled", leaveService.cancel(id));
    }

    @Operation(summary = "Approve a pending leave. The body with a note is optional.")
    @PatchMapping("/{id}/approve")
    public ApiResponse<LeaveResponse> approve(
            @PathVariable("id") Long id, @Valid @RequestBody(required = false) ApproveLeaveRequest request) {
        return ApiResponse.success("Leave approved",
                leaveService.approve(id, request == null ? null : request.note()));
    }

    @Operation(summary = "Reject a pending leave. The note tells the user why.")
    @PatchMapping("/{id}/reject")
    public ApiResponse<LeaveResponse> reject(
            @PathVariable("id") Long id, @Valid @RequestBody RejectLeaveRequest request) {
        return ApiResponse.success("Leave rejected", leaveService.reject(id, request.note()));
    }
}
