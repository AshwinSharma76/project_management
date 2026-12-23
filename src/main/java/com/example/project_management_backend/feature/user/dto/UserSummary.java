package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.user.entity.User;

/**
 * The few user fields shown inside other objects.
 *
 * @param username null for the administrator
 */
public record UserSummary(Long id, String fullName, String username) {

    /** @param user may be null, for example when a task has no assignee */
    public static UserSummary from(User user) {
        return user == null ? null : new UserSummary(user.getId(), user.getFullName(), user.getPublicUsername());
    }
}
