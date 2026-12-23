package com.example.project_management_backend.feature.project.dto;

import jakarta.validation.constraints.NotNull;

public record MilestoneCompletedRequest(@NotNull Boolean completed) {
}
