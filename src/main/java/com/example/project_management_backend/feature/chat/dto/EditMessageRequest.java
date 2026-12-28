package com.example.project_management_backend.feature.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * @param mentionedUserIds the people after an @ in the text; they must be in the chat
 * @param mentionAll for "@all": everybody in the chat
 */
public record EditMessageRequest(@NotBlank @Size(max = 4000) String text,
        @Size(max = 20) Set<@NotNull Long> mentionedUserIds, boolean mentionAll) {

    public EditMessageRequest {
        text = text == null ? null : text.strip();
        mentionedUserIds = mentionedUserIds == null ? Set.of() : mentionedUserIds;
    }
}
