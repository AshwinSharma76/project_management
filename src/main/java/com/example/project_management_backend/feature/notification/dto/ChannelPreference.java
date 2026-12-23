package com.example.project_management_backend.feature.notification.dto;

import com.example.project_management_backend.feature.notification.enums.NotificationType;
import jakarta.validation.constraints.NotNull;

/**
 * @param inApp shown in the notification list
 * @param email sent by email
 */
public record ChannelPreference(@NotNull NotificationType type, @NotNull Boolean inApp, @NotNull Boolean email) {
}
