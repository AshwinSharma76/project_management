package com.example.project_management_backend.feature.chat.dto;

import java.time.Instant;

/** @param lastSeenAt null for somebody who has never been online */
public record ChatUserResponse(Long id, String fullName, String username, boolean online, Instant lastSeenAt) {
}
