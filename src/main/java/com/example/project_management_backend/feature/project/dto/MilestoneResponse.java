package com.example.project_management_backend.feature.project.dto;

import com.example.project_management_backend.feature.project.entity.Milestone;
import java.time.Instant;
import java.time.LocalDate;

/** @param overdue not completed and the due date has passed */
public record MilestoneResponse(Long id, Long projectId, String name, String description, LocalDate dueDate,
        boolean completed, Instant completedAt, boolean overdue, long totalTasks, long doneTasks, Instant createdAt,
        Instant updatedAt) {

    /** @param progress null without tasks */
    public static MilestoneResponse from(Milestone m, MilestoneProgress progress, LocalDate today) {
        boolean completed = m.getCompletedAt() != null;
        return new MilestoneResponse(m.getId(), m.getProject().getId(), m.getName(), m.getDescription(),
                m.getDueDate(), completed, m.getCompletedAt(),
                !completed && m.getDueDate() != null && m.getDueDate().isBefore(today),
                progress == null ? 0 : progress.total(), progress == null ? 0 : progress.done(), m.getCreatedAt(),
                m.getUpdatedAt());
    }
}
