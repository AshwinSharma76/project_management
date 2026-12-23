package com.example.project_management_backend.feature.attendance.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.attendance.dto.CorrectionDecisionRequest;
import com.example.project_management_backend.feature.attendance.dto.CorrectionRequest;
import com.example.project_management_backend.feature.attendance.dto.CorrectionResponse;
import com.example.project_management_backend.feature.attendance.enums.CorrectionStatus;
import com.example.project_management_backend.feature.attendance.service.AttendanceCorrectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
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

@Tag(name = "Attendance corrections", description = "Ask for a change of wrong or missing times")
@RestController
@RequestMapping("/api/v1/attendance/corrections")
@RequiredArgsConstructor
public class AttendanceCorrectionController {

    private final AttendanceCorrectionService correctionService;

    @Operation(summary = "Ask for a correction of one of your last days, also of a day without check-in")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CorrectionResponse> request(@Valid @RequestBody CorrectionRequest request) {
        return ApiResponse.success("Correction requested", correctionService.request(request));
    }

    @Operation(summary = "Your corrections, newest first. Search looks in the reason. Sort: createdAt, date, status.")
    @GetMapping("/my")
    public ApiResponse<PageResponse<CorrectionResponse>> mine(
            @RequestParam(name = "status", required = false) CorrectionStatus status,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Corrections fetched",
                correctionService.mine(status, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Corrections you may decide on, newest first. Search looks in full name, username and "
            + "reason. Sort: createdAt, date, status, user.")
    @GetMapping
    public ApiResponse<PageResponse<CorrectionResponse>> team(
            @RequestParam(name = "status", required = false) CorrectionStatus status,
            @RequestParam(name = "userId", required = false) Long userId,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Corrections fetched",
                correctionService.team(status, userId, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Approve a correction. The times are written into the attendance.")
    @PatchMapping("/{id}/approve")
    public ApiResponse<CorrectionResponse> approve(@PathVariable("id") Long id,
            @Valid @RequestBody(required = false) CorrectionDecisionRequest request) {
        return ApiResponse.success("Correction approved",
                correctionService.approve(id, request == null ? null : request.note()));
    }

    @Operation(summary = "Reject a correction")
    @PatchMapping("/{id}/reject")
    public ApiResponse<CorrectionResponse> reject(@PathVariable("id") Long id,
            @Valid @RequestBody(required = false) CorrectionDecisionRequest request) {
        return ApiResponse.success("Correction rejected",
                correctionService.reject(id, request == null ? null : request.note()));
    }

    @Operation(summary = "Take back your own correction while it is pending")
    @PatchMapping("/{id}/cancel")
    public ApiResponse<CorrectionResponse> cancel(@PathVariable("id") Long id) {
        return ApiResponse.success("Correction cancelled", correctionService.cancel(id));
    }
}
