package com.example.project_management_backend.feature.notification.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What a user is told about. The channels can be changed by every user, see NotificationPreference. */
@Getter
@RequiredArgsConstructor
public enum NotificationType {
    TASK_ASSIGNED(true),
    /** The task is due soon; every user chooses how many days before. Has no actor. */
    TASK_DUE_SOON(true),
    /** Your own task is late. Has no actor. */
    TASK_OVERDUE(true),
    /** The task of somebody who reports to you, or a task in your project, is late. Has no actor. */
    TEAM_TASK_OVERDUE(true),
    COMMENT_ADDED(false), COMMENT_REPLY(false), COMMENT_MENTION(true),
    /** Disappears as soon as the message is read. */
    CHAT_MENTION(false),
    LEAVE_REQUESTED(true), LEAVE_APPROVED(true), LEAVE_REJECTED(true), LEAVE_CANCELLED(true),
    CORRECTION_REQUESTED(true), CORRECTION_APPROVED(true), CORRECTION_REJECTED(true);

    /** Whether it is also sent by email while the user has not decided. */
    private final boolean emailByDefault;
}
