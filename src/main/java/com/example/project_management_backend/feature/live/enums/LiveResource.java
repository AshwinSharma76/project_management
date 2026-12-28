package com.example.project_management_backend.feature.live.enums;

/** What changed. The client loads the lists again that show it. */
public enum LiveResource {
    PROJECT, PROJECT_MEMBER, MILESTONE, TASK, COMMENT, NOTIFICATION, USER, ROLE, DEPARTMENT,
    LEAVE, LEAVE_TYPE, LEAVE_LIMIT, HOLIDAY, ATTENDANCE, ATTENDANCE_CORRECTION, SHIFT,
    /** New messages, a new name, other members, or read in another tab. Its id is the chat. */
    CHAT,
    /** A message was edited or deleted. Its id is the message. */
    CHAT_MESSAGE,
    /** Somebody you write with came online or left. Its id is the user. */
    PRESENCE
}
