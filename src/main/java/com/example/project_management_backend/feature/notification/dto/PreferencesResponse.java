package com.example.project_management_backend.feature.notification.dto;

import java.util.List;

/**
 * @param emailAvailable false while the server cannot send emails
 * @param preferences every type
 */
public record PreferencesResponse(boolean emailAvailable, List<ChannelPreference> preferences) {
}
