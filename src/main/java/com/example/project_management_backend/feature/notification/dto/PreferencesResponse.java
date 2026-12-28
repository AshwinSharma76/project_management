package com.example.project_management_backend.feature.notification.dto;

import java.util.List;

/**
 * @param emailAvailable false while the server cannot send emails
 * @param taskReminderDays how many days before the due date TASK_DUE_SOON comes; 0 for the day itself
 * @param preferences every type
 */
public record PreferencesResponse(boolean emailAvailable, int taskReminderDays, List<ChannelPreference> preferences) {
}
