package com.example.project_management_backend.feature.chat.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.chat.dto.ChatMemberResponse;
import com.example.project_management_backend.feature.chat.dto.ChatResponse;
import com.example.project_management_backend.feature.chat.dto.ChatUnreadResponse;
import com.example.project_management_backend.feature.chat.dto.ChatUserResponse;
import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.live.dto.Presence;
import java.util.List;
import java.util.Set;

/** The chats of the current user. */
public interface ChatService {

    /** Those with the newest messages first. */
    PageResponse<ChatResponse> list(ChatType type, ListQuery query);

    ChatResponse get(Long id);

    ChatUnreadResponse countUnread();

    /** Opens the chat with this person; the first time it is created. */
    ChatResponse openDirect(Long userId);

    ChatResponse openProject(Long projectId);

    /** Everybody the current user can write to, by name. */
    PageResponse<ChatUserResponse> users(ListQuery query);

    /** Who is online. Leaves out the administrator. */
    List<Presence> presence(Set<Long> userIds);

    /** Everybody in the chat, by name. */
    PageResponse<ChatMemberResponse> members(Long id, ListQuery query);

    void markRead(Long id, Long messageId);
}
