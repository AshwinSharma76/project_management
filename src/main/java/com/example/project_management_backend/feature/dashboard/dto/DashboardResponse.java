package com.example.project_management_backend.feature.dashboard.dto;

/**
 * Archived projects are left out everywhere.
 *
 * @param projects projects the user can open; null without PROJECT_VIEW
 * @param tasks all tasks in those projects; null without TASK_VIEW
 * @param myTasks only the tasks assigned to the user; null without TASK_VIEW
 */
public record DashboardResponse(ProjectStats projects, TaskStats tasks, TaskStats myTasks) {
}
