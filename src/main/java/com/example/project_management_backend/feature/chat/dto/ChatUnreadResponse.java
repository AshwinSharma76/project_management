package com.example.project_management_backend.feature.chat.dto;

/** @param chats how many chats have unread messages; messages counts at most 100 for each of them */
public record ChatUnreadResponse(long chats, long messages) {
}
