package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import com.example.project_management_backend.feature.user.entity.User;
import java.time.LocalDate;
import java.util.List;

/**
 * What still depends on a user. Archived projects do not count.
 *
 * @param nothingLeft the user can be deactivated without leaving anything behind
 * @param tasks at most 100, the most urgent first
 * @param projects owned by the user
 * @param team active users who report to the user
 */
public record OpenWorkResponse(boolean nothingLeft, int openTasks, List<OpenTask> tasks, List<OwnedProject> projects,
        List<UserSummary> team) {

    private static final int MAX_TASKS = 100;

    public record OpenTask(Long id, String title, Long projectId, String projectName, TaskStatus status,
            LocalDate dueDate) {
    }

    public record OwnedProject(Long id, String name, ProjectStatus status) {
    }

    public static OpenWorkResponse from(List<Task> tasks, List<Project> projects, List<User> team) {
        return new OpenWorkResponse(tasks.isEmpty() && projects.isEmpty() && team.isEmpty(), tasks.size(),
                tasks.stream().limit(MAX_TASKS).map(t -> new OpenTask(t.getId(), t.getTitle(),
                        t.getProject().getId(), t.getProject().getName(), t.getStatus(), t.getDueDate())).toList(),
                projects.stream().map(p -> new OwnedProject(p.getId(), p.getName(), p.getStatus())).toList(),
                team.stream().map(UserSummary::from).toList());
    }
}
