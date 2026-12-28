package com.example.project_management_backend.feature.notification.service;

import com.example.project_management_backend.feature.notification.dto.ChannelPreference;
import com.example.project_management_backend.feature.notification.dto.PreferencesRequest;
import com.example.project_management_backend.feature.notification.dto.PreferencesResponse;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import java.util.Collection;
import java.util.Map;

public interface NotificationPreferenceService {

    /** How many days before the due date a user is reminded who has not decided. */
    int USUAL_REMINDER_DAYS = 1;

    PreferencesResponse mine();

    PreferencesResponse changeMine(PreferencesRequest request);

    /** The channels of each user for this type. */
    Map<Long, ChannelPreference> channels(NotificationType type, Collection<Long> userIds);
}
