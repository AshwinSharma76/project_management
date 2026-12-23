package com.example.project_management_backend.feature.leave.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.leave.dto.HolidayRequest;
import com.example.project_management_backend.feature.leave.dto.HolidayResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveLimitResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveLimitsRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveTypeRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveTypeResponse;
import com.example.project_management_backend.feature.leave.service.LeaveSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Leave settings", description = "Leave types, limits per department and holidays")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LeaveSettingsController {

    private final LeaveSettingsService settingsService;

    @Operation(summary = "List leave types, also inactive ones. Search looks in the name. "
            + "Sort: createdAt, name, daysPerYear.")
    @GetMapping("/leave-types")
    public ApiResponse<PageResponse<LeaveTypeResponse>> types(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Leave types fetched",
                settingsService.types(active, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Create a leave type. daysPerYear is the default for all departments; null means unlimited.")
    @PostMapping("/leave-types")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<LeaveTypeResponse> createType(@Valid @RequestBody LeaveTypeRequest request) {
        return ApiResponse.success("Leave type created", settingsService.createType(request));
    }

    @Operation(summary = "Update or deactivate a leave type")
    @PutMapping("/leave-types/{id}")
    public ApiResponse<LeaveTypeResponse> updateType(
            @PathVariable("id") Long id, @Valid @RequestBody LeaveTypeRequest request) {
        return ApiResponse.success("Leave type updated", settingsService.updateType(id, request));
    }

    @Operation(summary = "Leave limits of a department, one entry per active leave type")
    @GetMapping("/departments/{id}/leave-limits")
    public ApiResponse<List<LeaveLimitResponse>> limits(@PathVariable("id") Long id) {
        return ApiResponse.success("Leave limits fetched", settingsService.limits(id));
    }

    @Operation(summary = "Replace the leave limits of a department. Types that are left out use their default.")
    @PutMapping("/departments/{id}/leave-limits")
    public ApiResponse<List<LeaveLimitResponse>> replaceLimits(
            @PathVariable("id") Long id, @Valid @RequestBody LeaveLimitsRequest request) {
        return ApiResponse.success("Leave limits updated", settingsService.replaceLimits(id, request));
    }

    @Operation(summary = "Holidays of a calendar year. Without a year: the current one. "
            + "Search looks in the name. Sort: date, name.")
    @GetMapping("/holidays")
    public ApiResponse<PageResponse<HolidayResponse>> holidays(
            @RequestParam(name = "year", required = false) @Min(2000) @Max(2100) Integer year,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Holidays fetched",
                settingsService.holidays(year, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Add a holiday. Leave on that day is given back to the users.")
    @PostMapping("/holidays")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<HolidayResponse> addHoliday(@Valid @RequestBody HolidayRequest request) {
        return ApiResponse.success("Holiday added", settingsService.addHoliday(request));
    }

    @Operation(summary = "Delete a holiday")
    @DeleteMapping("/holidays/{id}")
    public ApiResponse<Void> deleteHoliday(@PathVariable("id") Long id) {
        settingsService.deleteHoliday(id);
        return ApiResponse.success("Holiday deleted", null);
    }
}
