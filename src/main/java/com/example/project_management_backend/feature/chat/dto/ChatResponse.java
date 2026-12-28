package com.example.project_management_backend.feature.chat.dto;

import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;

/**
 * One chat as the current user sees it.
 *
 * @param name of the other person, the group or the project
 * @param partner the other person; only for DIRECT
 * @param partnerOnline only for DIRECT, otherwise false
 * @param projectId only for PROJECT
 * @param groupAdmin whether the current user manages the group
 * @param canWrite false for viewers, archived projects and when the other person left the company
 * @param unreadCount 100 also stands for more than 100
 * @param lastMessage null without a message
 */
public record ChatResponse(Long id, ChatType type, String name, UserSummary partner, boolean partnerOnline,
        Instant partnerLastSeenAt, Long projectId, boolean groupAdmin, boolean canWrite, int unreadCount,
        LastMessage lastMessage) {

    /** @param text the beginning of the text; null when the message was deleted for everyone */
    public record LastMessage(Long id, UserSummary author, String text, boolean deleted, Instant createdAt) {
    }
}
