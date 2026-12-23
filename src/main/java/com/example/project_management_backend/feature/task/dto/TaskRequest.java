package com.example.project_management_backend.feature.task.dto;

import com.example.project_management_backend.feature.task.enums.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * @param priority when left out: MEDIUM on create, unchanged on update
 * @param assigneeId project owner or team member; when left out the task has no assignee
 * @param milestoneId of the same project; when left out the task has no milestone
 */
public record TaskRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 5000) String description,
        TaskPriority priority,
        Long assigneeId,
        LocalDate dueDate,
        Long milestoneId) {

    public TaskRequest {
        title = title == null ? null : title.trim();
    }
}
