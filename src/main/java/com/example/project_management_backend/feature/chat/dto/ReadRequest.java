package com.example.project_management_backend.feature.chat.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** @param messageId the newest message that was seen */
public record ReadRequest(@NotNull @Min(1) Long messageId) {
}
