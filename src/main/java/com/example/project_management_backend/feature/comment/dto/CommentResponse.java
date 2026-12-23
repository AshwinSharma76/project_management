package com.example.project_management_backend.feature.comment.dto;

import com.example.project_management_backend.feature.comment.entity.TaskComment;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/**
 * @param text null when the comment was deleted; it stays in the list while it has answers
 * @param parentId null for the first comment of a thread
 * @param editedAt null when it was never changed
 * @param replies oldest first; always empty for an answer
 */
public record CommentResponse(Long id, String text, UserSummary author, List<UserSummary> mentions, Long parentId,
        boolean deleted, Instant editedAt, Instant createdAt, List<CommentResponse> replies) {

    public static CommentResponse from(TaskComment c, List<CommentResponse> replies) {
        boolean deleted = c.getDeletedAt() != null;
        return new CommentResponse(c.getId(), deleted ? null : c.getText(), UserSummary.from(c.getAuthor()),
                c.getMentions().stream().map(UserSummary::from).sorted(Comparator.comparing(UserSummary::id)).toList(),
                c.getParent() == null ? null : c.getParent().getId(), deleted, c.getEditedAt(), c.getCreatedAt(),
                replies);
    }
}
