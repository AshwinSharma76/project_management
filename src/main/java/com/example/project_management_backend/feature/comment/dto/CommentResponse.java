package com.example.project_management_backend.feature.comment.dto;

import com.example.project_management_backend.feature.comment.entity.TaskComment;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;

public record CommentResponse(Long id, String text, UserSummary author, Instant createdAt) {

    public static CommentResponse from(TaskComment c) {
        return new CommentResponse(c.getId(), c.getText(), UserSummary.from(c.getAuthor()), c.getCreatedAt());
    }
}
