package com.example.project_management_backend.feature.live.dto;

import java.time.Instant;

/** @param lastSeenAt null for somebody who has never been online */
public record Presence(Long userId, boolean online, Instant lastSeenAt) {
}
