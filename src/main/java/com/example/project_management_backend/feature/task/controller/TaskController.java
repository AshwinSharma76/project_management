package com.example.project_management_backend.feature.task.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.task.dto.TaskRequest;
import com.example.project_management_backend.feature.task.dto.TaskResponse;
import com.example.project_management_backend.feature.task.dto.TaskStatusRequest;
import com.example.project_management_backend.feature.task.enums.TaskPriority;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import com.example.project_management_backend.feature.task.service.TaskService;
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

@Tag(name = "Tasks", description = "Work inside a project")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @Operation(summary = "Create a task. Project owner and leads. "
            + "The assignee must be the owner or a team member who is not a viewer.")
    @PostMapping("/projects/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TaskResponse> create(
            @PathVariable("projectId") Long projectId, @Valid @RequestBody TaskRequest request) {
        return ApiResponse.success("Task created", taskService.create(projectId, request));
    }

    @Operation(summary = "List the tasks of a project, newest first. Search looks in title and description. "
            + "Sort: title, status, priority, assignee, dueDate, createdAt, updatedAt.")
    @GetMapping("/projects/{projectId}/tasks")
    public ApiResponse<PageResponse<TaskResponse>> list(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "status", required = false) TaskStatus status,
            @RequestParam(name = "priority", required = false) TaskPriority priority,
            @RequestParam(name = "assigneeId", required = false) Long assigneeId,
            @RequestParam(name = "milestoneId", required = false) Long milestoneId,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Tasks fetched",
                taskService.list(projectId, status, priority, assigneeId, milestoneId,
                        new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "List tasks assigned to you in all active projects, earliest due date first. "
            + "Search looks in title, description and project name. "
            + "Sort: title, status, priority, project, dueDate, createdAt, updatedAt.")
    @GetMapping("/tasks/my")
    public ApiResponse<PageResponse<TaskResponse>> listMine(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "status", required = false) TaskStatus status,
            @RequestParam(name = "priority", required = false) TaskPriority priority,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Tasks fetched",
                taskService.listMine(status, priority, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Get one task")
    @GetMapping("/tasks/{id}")
    public ApiResponse<TaskResponse> get(@PathVariable("id") Long id) {
        return ApiResponse.success("Task fetched", taskService.get(id));
    }

    @Operation(summary = "Update a task. Project owner and leads. "
            + "Leaving out assigneeId or milestoneId removes it.")
    @PutMapping("/tasks/{id}")
    public ApiResponse<TaskResponse> update(@PathVariable("id") Long id, @Valid @RequestBody TaskRequest request) {
        return ApiResponse.success("Task updated", taskService.update(id, request));
    }

    @Operation(summary = "Change the status. For the assignee, the project owner and leads.")
    @PatchMapping("/tasks/{id}/status")
    public ApiResponse<TaskResponse> changeStatus(
            @PathVariable("id") Long id, @Valid @RequestBody TaskStatusRequest request) {
        return ApiResponse.success("Task status changed", taskService.changeStatus(id, request.status()));
    }
}
