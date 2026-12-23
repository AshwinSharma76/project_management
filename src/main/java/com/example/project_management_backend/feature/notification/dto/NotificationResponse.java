package com.example.project_management_backend.feature.notification.dto;

import com.example.project_management_backend.feature.notification.entity.Notification;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;

/** @param actor who caused it */
public record NotificationResponse(Long id, NotificationType type, UserSummary actor, TaskSummary task,
        ProjectSummary project, boolean read, Instant createdAt) {

    public record TaskSummary(Long id, String title) {
    }

    public record ProjectSummary(Long id, String name) {
    }

    public static NotificationResponse from(Notification n) {
        Project project = n.getTask().getProject();
        return new NotificationResponse(n.getId(), n.getType(), UserSummary.from(n.getActor()),
                new TaskSummary(n.getTask().getId(), n.getTask().getTitle()),
                new ProjectSummary(project.getId(), project.getName()), n.getReadAt() != null, n.getCreatedAt());
    }
}
