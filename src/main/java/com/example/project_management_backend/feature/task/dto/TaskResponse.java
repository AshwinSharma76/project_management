package com.example.project_management_backend.feature.task.dto;

import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.enums.TaskPriority;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;
import java.time.LocalDate;

/**
 * @param assignee null when nobody is assigned
 * @param milestone null when it belongs to none
 */
public record TaskResponse(Long id, ProjectSummary project, String title, String description, TaskStatus status,
        TaskPriority priority, UserSummary assignee, UserSummary createdBy, LocalDate dueDate,
        MilestoneSummary milestone,
        Instant createdAt, Instant updatedAt) {

    public record ProjectSummary(Long id, String name) {
    }

    public record MilestoneSummary(Long id, String name) {
    }

    public static TaskResponse from(Task t) {
        return new TaskResponse(t.getId(), new ProjectSummary(t.getProject().getId(), t.getProject().getName()),
                t.getTitle(), t.getDescription(), t.getStatus(), t.getPriority(), UserSummary.from(t.getAssignee()),
                UserSummary.from(t.getCreatedBy()), t.getDueDate(),
                t.getMilestone() == null ? null
                        : new MilestoneSummary(t.getMilestone().getId(), t.getMilestone().getName()),
                t.getCreatedAt(), t.getUpdatedAt());
    }
}
