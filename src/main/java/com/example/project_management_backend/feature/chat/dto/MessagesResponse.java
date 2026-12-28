package com.example.project_management_backend.feature.chat.dto;

import java.util.List;

/**
 * A part of the messages, oldest first.
 *
 * @param hasMore whether there are more in the direction that was asked for
 */
public record MessagesResponse(List<ChatMessageResponse> items, boolean hasMore) {
}
