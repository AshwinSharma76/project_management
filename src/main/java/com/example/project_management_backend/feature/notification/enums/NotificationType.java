package com.example.project_management_backend.feature.notification.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What a user is told about. The channels can be changed by every user, see NotificationPreference. */
@Getter
@RequiredArgsConstructor
public enum NotificationType {
    TASK_ASSIGNED(true),
    /** The task is due tomorrow or today. Has no actor. */
    TASK_DUE_SOON(true),
    COMMENT_ADDED(false), COMMENT_REPLY(false), COMMENT_MENTION(true),
    LEAVE_REQUESTED(true), LEAVE_APPROVED(true), LEAVE_REJECTED(true), LEAVE_CANCELLED(true),
    CORRECTION_REQUESTED(true), CORRECTION_APPROVED(true), CORRECTION_REJECTED(true);

    /** Whether it is also sent by email while the user has not decided. */
    private final boolean emailByDefault;
}
