package com.example.project_management_backend.feature.chat.service;

import com.example.project_management_backend.feature.chat.dto.ChatResponse;
import com.example.project_management_backend.feature.chat.dto.GroupRequest;
import java.util.Set;

/** Groups anybody can create. Whoever creates one manages it. */
public interface ChatGroupService {

    ChatResponse create(GroupRequest request);

    ChatResponse rename(Long id, String name);

    /** New members see what is written from now on. */
    ChatResponse addMembers(Long id, Set<Long> userIds);

    /**
     * Members can leave. When the last administrator goes, the longest member takes over. An empty group is deleted.
     */
    void removeMember(Long id, Long userId);
}
