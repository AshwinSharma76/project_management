package com.example.project_management_backend.feature.chat.dto;

import com.example.project_management_backend.feature.chat.entity.ChatMessage;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;
import java.util.List;

/**
 * @param text null when the message was deleted for everyone
 * @param mentions the people mentioned by name
 * @param mentionAll whether everybody in the chat is mentioned
 * @param replyTo the answered message; null when this is not an answer
 * @param editedAt null when it was never changed
 * @param deletedByOther deleted by the project owner or an administrator, not by its author
 * @param canEdit whether the current user may change it now
 * @param canDeleteForEveryone whether the current user may delete it for everyone now
 */
public record ChatMessageResponse(Long id, Long chatId, UserSummary author, String text,
        List<UserSummary> mentions, boolean mentionAll, Quote replyTo, Instant createdAt, Instant editedAt,
        boolean deleted, boolean deletedByOther, boolean canEdit, boolean canDeleteForEveryone) {

    /** @param text the beginning of the text; null when deleted, or older than what the user may see */
    public record Quote(Long id, UserSummary author, String text, boolean deleted) {

        static Quote of(ChatMessage m, long visibleFrom) {
            if (m == null) {
                return null;
            }
            String text = m.getId() <= visibleFrom ? null : m.preview();
            return new Quote(m.getId(), UserSummary.from(m.getAuthor()), text, m.isDeleted());
        }
    }

    public static ChatMessageResponse from(ChatMessage m, List<UserSummary> mentions, long visibleFrom,
            boolean canEdit, boolean canDelete) {
        return new ChatMessageResponse(m.getId(), m.getRoomId(), UserSummary.from(m.getAuthor()), m.getText(),
                mentions, m.isMentionAll(), Quote.of(m.getReplyTo(), visibleFrom),
                m.getCreatedAt(), m.getEditedAt(), m.isDeleted(),
                m.isDeleted() && !m.isBy(m.getDeletedBy()), canEdit, canDelete);
    }
}
