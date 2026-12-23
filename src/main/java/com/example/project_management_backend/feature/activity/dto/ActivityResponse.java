package com.example.project_management_backend.feature.activity.dto;

import com.example.project_management_backend.feature.activity.entity.Activity;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;
import java.util.List;

/** @param task null when the activity is about the project or its team */
public record ActivityResponse(Long id, ActivityType type, UserSummary actor, TaskSummary task, List<Change> changes,
        Instant createdAt) {

    public record TaskSummary(Long id, String title) {
    }

    public static ActivityResponse from(Activity a) {
        TaskSummary task = a.getTask() == null ? null : new TaskSummary(a.getTask().getId(), a.getTask().getTitle());
        return new ActivityResponse(a.getId(), a.getType(), UserSummary.from(a.getActor()), task, a.getChanges(),
                a.getCreatedAt());
    }
}
