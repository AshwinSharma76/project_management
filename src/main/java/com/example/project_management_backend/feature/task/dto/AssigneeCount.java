package com.example.project_management_backend.feature.task.dto;

/**
 * @param userId null, like the names, for tasks without an assignee
 * @param username also null for the administrator
 */
public record AssigneeCount(Long userId, String fullName, String username, Long total, Long open, Long overdue) {
}
