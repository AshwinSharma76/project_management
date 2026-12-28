package com.example.project_management_backend.feature.chat.dto;

import jakarta.validation.constraints.NotNull;

public record DirectChatRequest(@NotNull Long userId) {
}
