package com.example.project_management_backend.feature.notification.service;

import com.example.project_management_backend.feature.notification.dto.ChannelPreference;
import com.example.project_management_backend.feature.notification.dto.PreferencesRequest;
import com.example.project_management_backend.feature.notification.dto.PreferencesResponse;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import java.util.Collection;
import java.util.Map;

public interface NotificationPreferenceService {

    PreferencesResponse mine();

    PreferencesResponse changeMine(PreferencesRequest request);

    /** The channels of each user for this type. */
    Map<Long, ChannelPreference> channels(NotificationType type, Collection<Long> userIds);
}
