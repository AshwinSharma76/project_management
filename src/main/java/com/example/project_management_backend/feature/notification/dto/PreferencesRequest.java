package com.example.project_management_backend.feature.notification.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** @param preferences types that are left out stay as they are */
public record PreferencesRequest(@NotEmpty @Size(max = 50) List<@NotNull @Valid ChannelPreference> preferences) {
}
