package com.example.project_management_backend.feature.department.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.department.dto.DepartmentRequest;
import com.example.project_management_backend.feature.department.dto.DepartmentResponse;
import com.example.project_management_backend.feature.department.dto.DepartmentStatusRequest;
import com.example.project_management_backend.feature.department.service.DepartmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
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

@Tag(name = "Departments", description = "Departments decide the leave limits of their users")
@RestController
@RequestMapping("/api/v1/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentService departmentService;

    @Operation(summary = "List departments, also inactive ones. Search looks in the name. Sort: name, createdAt.")
    @GetMapping
    public ApiResponse<PageResponse<DepartmentResponse>> list(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Departments fetched",
                departmentService.list(active, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Create a department. The name must be unique (409).")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DepartmentResponse> create(@Valid @RequestBody DepartmentRequest request) {
        return ApiResponse.success("Department created", departmentService.create(request));
    }

    @Operation(summary = "Rename a department")
    @PutMapping("/{id}")
    public ApiResponse<DepartmentResponse> rename(
            @PathVariable("id") Long id, @Valid @RequestBody DepartmentRequest request) {
        return ApiResponse.success("Department updated", departmentService.rename(id, request));
    }

    @Operation(summary = "Activate or deactivate a department. It must have no users to be deactivated (409).")
    @PatchMapping("/{id}/status")
    public ApiResponse<DepartmentResponse> changeStatus(
            @PathVariable("id") Long id, @Valid @RequestBody DepartmentStatusRequest request) {
        return ApiResponse.success(request.active() ? "Department activated" : "Department deactivated",
                departmentService.changeStatus(id, request.active()));
    }
}
