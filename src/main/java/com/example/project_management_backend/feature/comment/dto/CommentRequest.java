package com.example.project_management_backend.feature.comment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** @param mentionedUserIds the people after an @ in the text: the project owner or team members */
public record CommentRequest(@NotBlank @Size(max = 2000) String text,
        @Size(max = 20) Set<@NotNull Long> mentionedUserIds) {
    public CommentRequest {
        text = text == null ? null : text.trim();
        mentionedUserIds = mentionedUserIds == null ? Set.of() : mentionedUserIds;
    }
}
