package com.example.project_management_backend.feature.notification.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.feature.attendance.entity.AttendanceCorrection;
import com.example.project_management_backend.feature.comment.entity.TaskComment;
import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.notification.dto.NotificationResponse;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.user.entity.User;
import java.util.List;

/** Nobody is told about their own actions. Every method for an event runs in the transaction of the event itself. */
public interface NotificationService {

    /** Tells the assignee. */
    void taskAssigned(Actor actor, Task task);

    /** Tells the new assignee of all these tasks, with a single email. */
    void tasksHandedOver(Actor actor, User assignee, List<Task> tasks);

    /** Tells every assignee that the task has to be done soon. */
    void tasksDueSoon(List<Task> tasks);

    /**
     * Tells every assignee that the task is late, and their manager. When the manager cannot open the project, the
     * project owner hears of it instead. Each of them gets a single email.
     */
    void tasksOverdue(List<Task> tasks);

    /**
     * Tells the mentioned people, the author of the answered comment, the project owner, the assignee and everybody in
     * the team who commented before. Each of them once.
     *
     * @param repliedTo null when it is not an answer
     */
    void commentAdded(TaskComment comment, User repliedTo);

    /** @param users the people who were not mentioned before */
    void mentioned(TaskComment comment, List<User> users);

    /** @param actor who changed the leave; left out when among the receivers */
    void leaveChanged(User actor, LeaveRequest leave, NotificationType type, List<User> receivers);

    /** @param actor who asked or decided */
    void correctionChanged(User actor, AttendanceCorrection correction, NotificationType type, List<User> receivers);

    PageResponse<NotificationResponse> listMine(boolean unreadOnly, NotificationType type, ListQuery query);

    long countUnread();

    void markRead(Long id);

    int markAllRead();
}
