package com.example.project_management_backend.feature.project.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.project.dto.AddMembersRequest;
import com.example.project_management_backend.feature.project.dto.ArchiveRequest;
import com.example.project_management_backend.feature.project.dto.CopyProjectRequest;
import com.example.project_management_backend.feature.project.dto.CopyProjectResponse;
import com.example.project_management_backend.feature.project.dto.MemberRoleRequest;
import com.example.project_management_backend.feature.project.dto.ProjectMemberResponse;
import com.example.project_management_backend.feature.project.dto.ProjectRequest;
import com.example.project_management_backend.feature.project.dto.ProjectResponse;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.project.service.ProjectService;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Projects", description = "Projects you own or work on, and their teams")
@RestController
@RequestMapping("/api/v1/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @Operation(summary = "Create a project. Without ownerId you become the owner.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ProjectResponse> create(@Valid @RequestBody ProjectRequest request) {
        return ApiResponse.success("Project created", projectService.create(request));
    }

    @Operation(summary = "List projects you own or work on (all projects with PROJECT_VIEW_ALL), newest first. "
            + "Search looks in name and description. "
            + "Sort: name, status, owner, startDate, endDate, createdAt, updatedAt.")
    @GetMapping
    public ApiResponse<PageResponse<ProjectResponse>> list(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "status", required = false) ProjectStatus status,
            @RequestParam(name = "ownerId", required = false) Long ownerId,
            @RequestParam(name = "archived", defaultValue = "false") boolean archived,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Projects fetched",
                projectService.list(status, ownerId, archived, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Get one project")
    @GetMapping("/{id}")
    public ApiResponse<ProjectResponse> get(@PathVariable("id") Long id) {
        return ApiResponse.success("Project fetched", projectService.get(id));
    }

    @Operation(summary = "Update a project. Owner only. Archived projects cannot be changed (409).")
    @PutMapping("/{id}")
    public ApiResponse<ProjectResponse> update(
            @PathVariable("id") Long id, @Valid @RequestBody ProjectRequest request) {
        return ApiResponse.success("Project updated", projectService.update(id, request));
    }

    @Operation(summary = "Archive or restore a project. Owner only.")
    @PatchMapping("/{id}/archive")
    public ApiResponse<ProjectResponse> changeArchived(
            @PathVariable("id") Long id, @Valid @RequestBody ArchiveRequest request) {
        return ApiResponse.success(request.archived() ? "Project archived" : "Project restored",
                projectService.changeArchived(id, request.archived()));
    }

    @Operation(summary = "List the team of a project. Search looks in full name and username. "
            + "Sort: fullName, username, role, projectRole, addedAt.")
    @GetMapping("/{id}/members")
    public ApiResponse<PageResponse<ProjectMemberResponse>> members(
            @PathVariable("id") Long id,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Project members fetched",
                projectService.members(id, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Add active users below your own level to the team. Owner only.")
    @PostMapping("/{id}/members")
    public ApiResponse<List<ProjectMemberResponse>> addMembers(
            @PathVariable("id") Long id, @Valid @RequestBody AddMembersRequest request) {
        return ApiResponse.success("Project members added",
                projectService.addMembers(id, request.userIds(), request.role()));
    }

    @Operation(summary = "Change the role of a team member in this project. Owner only. "
            + "Whoever becomes VIEWER loses the open tasks.")
    @PatchMapping("/{id}/members/{userId}")
    public ApiResponse<ProjectMemberResponse> changeMemberRole(@PathVariable("id") Long id,
            @PathVariable("userId") Long userId, @Valid @RequestBody MemberRoleRequest request) {
        return ApiResponse.success("Project member updated",
                projectService.changeMemberRole(id, userId, request.role()));
    }

    @Operation(summary = "Create a new project like this one: description, milestones, tasks and team. "
            + "Tasks start as TODO without assignee; comments and history are not copied.")
    @PostMapping("/{id}/copy")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CopyProjectResponse> copy(
            @PathVariable("id") Long id, @Valid @RequestBody CopyProjectRequest request) {
        return ApiResponse.success("Project copied", projectService.copy(id, request));
    }

    @Operation(summary = "Remove a user from the team. Owner only.")
    @DeleteMapping("/{id}/members/{userId}")
    public ApiResponse<Void> removeMember(@PathVariable("id") Long id, @PathVariable("userId") Long userId) {
        projectService.removeMember(id, userId);
        return ApiResponse.success("Project member removed", null);
    }
}
