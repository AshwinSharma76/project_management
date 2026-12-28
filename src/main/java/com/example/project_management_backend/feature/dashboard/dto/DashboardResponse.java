package com.example.project_management_backend.feature.dashboard.dto;

import com.example.project_management_backend.feature.attendance.dto.DayStats;
/**
 * Archived projects are left out everywhere.
 *
 * @param projects projects the user can open; null without PROJECT_VIEW
 * @param tasks all tasks in those projects; null without TASK_VIEW
 * @param myTasks only the tasks assigned to the user; null without TASK_VIEW
 * @param attendanceToday users below the own level; null without ATTENDANCE_VIEW
 * @param pendingApprovals what the user has to decide on; null without LEAVE_APPROVE and ATTENDANCE_APPROVE
 */
public record DashboardResponse(ProjectStats projects, TaskStats tasks, TaskStats myTasks,
        DayStats attendanceToday, PendingApprovals pendingApprovals) {
}
