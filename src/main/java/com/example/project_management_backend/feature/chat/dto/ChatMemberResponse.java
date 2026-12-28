package com.example.project_management_backend.feature.chat.dto;

import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;

/**
 * @param admin of the group, or the owner of the project
 * @param lastSeenAt null for somebody who has never been online
 */
public record ChatMemberResponse(UserSummary user, boolean admin, boolean online, Instant lastSeenAt) {
}
