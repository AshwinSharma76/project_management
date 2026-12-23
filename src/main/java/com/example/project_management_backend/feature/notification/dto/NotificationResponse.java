package com.example.project_management_backend.feature.notification.dto;

import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import com.example.project_management_backend.feature.notification.entity.Notification;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;
import java.time.LocalDate;

/**
 * @param actor who caused it
 * @param task null for leave notifications, like project
 * @param leave null for task notifications
 */
public record NotificationResponse(Long id, NotificationType type, UserSummary actor, TaskSummary task,
        ProjectSummary project, LeaveSummary leave, boolean read, Instant createdAt) {

    public record TaskSummary(Long id, String title) {
    }

    public record ProjectSummary(Long id, String name) {
    }

    public record LeaveSummary(Long id, String leaveType, LocalDate startDate, LocalDate endDate, LeaveStatus status) {
    }

    public static NotificationResponse from(Notification n) {
        LeaveRequest leave = n.getLeaveRequest();
        if (leave != null) {
            return new NotificationResponse(n.getId(), n.getType(), UserSummary.from(n.getActor()), null, null,
                    new LeaveSummary(leave.getId(), leave.getLeaveType().getName(), leave.getStartDate(),
                            leave.getEndDate(), leave.getStatus()), n.getReadAt() != null, n.getCreatedAt());
        }
        Project project = n.getTask().getProject();
        return new NotificationResponse(n.getId(), n.getType(), UserSummary.from(n.getActor()),
                new TaskSummary(n.getTask().getId(), n.getTask().getTitle()),
                new ProjectSummary(project.getId(), project.getName()), null, n.getReadAt() != null, n.getCreatedAt());
    }
}
