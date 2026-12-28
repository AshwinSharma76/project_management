package com.example.project_management_backend.feature.chat.service;

import com.example.project_management_backend.feature.chat.dto.ChatMessageResponse;
import com.example.project_management_backend.feature.chat.dto.EditMessageRequest;
import com.example.project_management_backend.feature.chat.dto.MessageRequest;
import com.example.project_management_backend.feature.chat.dto.MessagesResponse;
import com.example.project_management_backend.feature.chat.enums.DeleteFor;

public interface ChatMessageService {

    /**
     * A part of the messages, never all of them. Without before and after: the newest.
     *
     * @param before only older messages than this one
     * @param after only newer messages than this one
     */
    MessagesResponse list(Long chatId, Long before, Long after, int limit);

    ChatMessageResponse get(Long id);

    ChatMessageResponse send(Long chatId, MessageRequest request);

    ChatMessageResponse edit(Long id, EditMessageRequest request);

    void delete(Long id, DeleteFor who);
}
