package com.example.project_management_backend.feature.attendance.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.attendance.dto.ShiftRequest;
import com.example.project_management_backend.feature.attendance.dto.ShiftResponse;
import com.example.project_management_backend.feature.attendance.dto.ShiftStatusRequest;
import com.example.project_management_backend.feature.attendance.service.ShiftService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Shifts", description = "Planned working hours. Users get a shift with PUT /users/{id}/employment.")
@RestController
@RequestMapping("/api/v1/shifts")
@RequiredArgsConstructor
public class ShiftController {

    private final ShiftService shiftService;

    @Operation(summary = "List shifts by name. Search looks in the name. Sort: name, startTime, createdAt.")
    @GetMapping
    public ApiResponse<PageResponse<ShiftResponse>> list(
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Shifts fetched",
                shiftService.list(active, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Create a shift. An end before the start is on the next day.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ShiftResponse> create(@Valid @RequestBody ShiftRequest request) {
        return ApiResponse.success("Shift created", shiftService.create(request));
    }

    @Operation(summary = "Update a shift. Days that are already recorded do not change.")
    @PutMapping("/{id}")
    public ApiResponse<ShiftResponse> update(@PathVariable("id") Long id, @Valid @RequestBody ShiftRequest request) {
        return ApiResponse.success("Shift updated", shiftService.update(id, request));
    }

    @Operation(summary = "Activate or deactivate a shift. Not while it is the default or users have it (409).")
    @PatchMapping("/{id}/status")
    public ApiResponse<ShiftResponse> changeStatus(
            @PathVariable("id") Long id, @Valid @RequestBody ShiftStatusRequest request) {
        return ApiResponse.success(request.active() ? "Shift activated" : "Shift deactivated",
                shiftService.changeStatus(id, request.active()));
    }

    @Operation(summary = "Use this shift for everybody without a shift of their own")
    @PatchMapping("/{id}/default")
    public ApiResponse<ShiftResponse> makeDefault(@PathVariable("id") Long id) {
        return ApiResponse.success("Default shift changed", shiftService.makeDefault(id));
    }
}
