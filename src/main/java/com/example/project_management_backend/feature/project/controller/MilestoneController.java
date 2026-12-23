package com.example.project_management_backend.feature.project.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.project.dto.MilestoneCompletedRequest;
import com.example.project_management_backend.feature.project.dto.MilestoneRequest;
import com.example.project_management_backend.feature.project.dto.MilestoneResponse;
import com.example.project_management_backend.feature.project.service.MilestoneService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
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

@Tag(name = "Milestones", description = "Steps of a project with their tasks")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class MilestoneController {

    private final MilestoneService milestoneService;

    @Operation(summary = "List the milestones of a project with their progress, earliest due date first. "
            + "Search looks in name and description. Sort: dueDate, name, createdAt.")
    @GetMapping("/projects/{projectId}/milestones")
    public ApiResponse<PageResponse<MilestoneResponse>> list(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "completed", required = false) Boolean completed,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Milestones fetched",
                milestoneService.list(projectId, completed, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Create a milestone. Project owner and leads.")
    @PostMapping("/projects/{projectId}/milestones")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MilestoneResponse> create(
            @PathVariable("projectId") Long projectId, @Valid @RequestBody MilestoneRequest request) {
        return ApiResponse.success("Milestone created", milestoneService.create(projectId, request));
    }

    @Operation(summary = "Update a milestone. Project owner and leads.")
    @PutMapping("/milestones/{id}")
    public ApiResponse<MilestoneResponse> update(
            @PathVariable("id") Long id, @Valid @RequestBody MilestoneRequest request) {
        return ApiResponse.success("Milestone updated", milestoneService.update(id, request));
    }

    @Operation(summary = "Complete or reopen a milestone. Its tasks do not change. Project owner and leads.")
    @PatchMapping("/milestones/{id}/completed")
    public ApiResponse<MilestoneResponse> changeCompleted(
            @PathVariable("id") Long id, @Valid @RequestBody MilestoneCompletedRequest request) {
        return ApiResponse.success(request.completed() ? "Milestone completed" : "Milestone reopened",
                milestoneService.changeCompleted(id, request.completed()));
    }

    @Operation(summary = "Delete a milestone. Its tasks stay in the project. Project owner and leads.")
    @DeleteMapping("/milestones/{id}")
    public ApiResponse<Void> delete(@PathVariable("id") Long id) {
        milestoneService.delete(id);
        return ApiResponse.success("Milestone deleted", null);
    }
}
