package com.example.project_management_backend.feature.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * @param replyToId the message this one answers; optional
 * @param mentionedUserIds the people after an @ in the text; they must be in the chat
 * @param mentionAll for "@all": everybody in the chat
 */
public record MessageRequest(@NotBlank @Size(max = 4000) String text, Long replyToId,
        @Size(max = 20) Set<@NotNull Long> mentionedUserIds, boolean mentionAll) {

    public MessageRequest {
        text = text == null ? null : text.strip();
        mentionedUserIds = mentionedUserIds == null ? Set.of() : mentionedUserIds;
    }
}
