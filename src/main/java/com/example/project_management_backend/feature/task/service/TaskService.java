package com.example.project_management_backend.feature.task.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.task.dto.TaskRequest;
import com.example.project_management_backend.feature.task.dto.TaskResponse;
import com.example.project_management_backend.feature.task.enums.TaskPriority;
import com.example.project_management_backend.feature.task.enums.TaskStatus;

public interface TaskService {

    TaskResponse create(Long projectId, TaskRequest request);

    PageResponse<TaskResponse> list(Long projectId, TaskStatus status, TaskPriority priority, Long assigneeId,
            Long milestoneId,
            ListQuery query);

    /** Tasks assigned to the current user, the most urgent due date first. */
    PageResponse<TaskResponse> listMine(TaskStatus status, TaskPriority priority, ListQuery query);

    TaskResponse get(Long id);

    TaskResponse update(Long id, TaskRequest request);

    /** For the assignee and for whoever manages the project. */
    TaskResponse changeStatus(Long id, TaskStatus status);
}
