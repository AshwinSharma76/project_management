package com.example.project_management_backend.feature.notification.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * What is left out stays as it is.
 *
 * @param taskReminderDays how many days before the due date to be reminded of a task; 0 for the day itself
 */
public record PreferencesRequest(@Size(min = 1, max = 50) List<@NotNull @Valid ChannelPreference> preferences,
        @Min(0) @Max(30) Integer taskReminderDays) {
}
