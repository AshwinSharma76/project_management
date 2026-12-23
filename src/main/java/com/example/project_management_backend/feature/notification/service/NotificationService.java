package com.example.project_management_backend.feature.notification.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.notification.dto.NotificationResponse;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.user.entity.User;
import java.util.List;

/** Nobody is told about their own actions. */
public interface NotificationService {

    /** Tells the assignee. Runs in the transaction of the action itself. */
    void taskAssigned(Actor actor, Task task);

    /** Tells the project owner, the assignee and everybody in the team who commented before. */
    void commentAdded(Actor actor, Task task);

    /** @param actor who changed the leave; left out when among the receivers */
    void leaveChanged(User actor, LeaveRequest leave, NotificationType type, List<User> receivers);

    PageResponse<NotificationResponse> listMine(boolean unreadOnly, NotificationType type, ListQuery query);

    long countUnread();

    void markRead(Long id);

    int markAllRead();
}
