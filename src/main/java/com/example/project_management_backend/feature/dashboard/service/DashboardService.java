package com.example.project_management_backend.feature.dashboard.service;

import com.example.project_management_backend.feature.dashboard.dto.DashboardResponse;
import com.example.project_management_backend.feature.dashboard.dto.ProjectSummaryResponse;

public interface DashboardService {

    DashboardResponse overview();

    ProjectSummaryResponse projectSummary(Long projectId);
}
