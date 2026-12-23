package com.example.project_management_backend.feature.task.dto;

import com.example.project_management_backend.feature.task.enums.TaskStatus;

public record TaskStatusCount(TaskStatus status, Long total, Long overdue, Long dueSoon) {
}
