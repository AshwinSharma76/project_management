package com.example.project_management_backend.feature.task.dto;

import com.example.project_management_backend.feature.task.enums.TaskStatus;
import jakarta.validation.constraints.NotNull;

public record TaskStatusRequest(@NotNull TaskStatus status) {
}
