package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.project.enums.ProjectStatus;

public record ProjectStatusCount(ProjectStatus status, Long total) {
}
