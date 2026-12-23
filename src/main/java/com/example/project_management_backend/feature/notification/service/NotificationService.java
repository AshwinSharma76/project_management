package com.example.project_management_backend.feature.notification.service;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.feature.notification.dto.NotificationResponse;
import com.example.project_management_backend.feature.task.entity.Task;

/** Nobody is told about their own actions. */
public interface NotificationService {

    /** Tells the assignee. Runs in the transaction of the action itself. */
    void taskAssigned(Actor actor, Task task);

    /** Tells the project owner, the assignee and everybody in the team who commented before. */
    void commentAdded(Actor actor, Task task);

    PageResponse<NotificationResponse> listMine(boolean unreadOnly, int page, int size);

    long countUnread();

    void markRead(Long id);

    int markAllRead();
}
