package com.example.project_management_backend.feature.activity.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.activity.dto.ActivityResponse;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.activity.service.ActivityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Activity", description = "Who changed what, and when")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityService activityService;

    @Operation(summary = "History of a project with its team, tasks and comments, newest first. "
            + "Search looks in person and task title. Sort: createdAt, actor.")
    @GetMapping("/projects/{projectId}/activity")
    public ApiResponse<PageResponse<ActivityResponse>> forProject(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "type", required = false) ActivityType type,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Activity fetched",
                activityService.listForProject(projectId, type, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "History of one task, newest first. Search looks in person and task title. "
            + "Sort: createdAt, actor.")
    @GetMapping("/tasks/{taskId}/activity")
    public ApiResponse<PageResponse<ActivityResponse>> forTask(
            @PathVariable("taskId") Long taskId,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "type", required = false) ActivityType type,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Activity fetched",
                activityService.listForTask(taskId, type, new ListQuery(search, sort, page, size)));
    }
}
