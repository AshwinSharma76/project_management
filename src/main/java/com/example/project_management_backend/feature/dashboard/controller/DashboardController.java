package com.example.project_management_backend.feature.dashboard.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.feature.dashboard.dto.DashboardResponse;
import com.example.project_management_backend.feature.dashboard.dto.ProjectSummaryResponse;
import com.example.project_management_backend.feature.dashboard.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Dashboard", description = "Numbers for the start page and for one project")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @Operation(summary = "Project and task counts, today's attendance and waiting approvals for the current user.")
    @GetMapping("/dashboard")
    public ApiResponse<DashboardResponse> overview() {
        return ApiResponse.success("Dashboard fetched", dashboardService.overview());
    }

    @Operation(summary = "Progress, task counts and workload per person of one project")
    @GetMapping("/projects/{projectId}/summary")
    public ApiResponse<ProjectSummaryResponse> projectSummary(@PathVariable("projectId") Long projectId) {
        return ApiResponse.success("Project summary fetched", dashboardService.projectSummary(projectId));
    }
}
