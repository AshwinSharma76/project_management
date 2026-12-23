package com.example.project_management_backend.feature.activity.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.feature.activity.dto.ActivityResponse;
import com.example.project_management_backend.feature.activity.dto.Change;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.task.entity.Task;
import java.util.List;

public interface ActivityService {

    /** Must run in the transaction of the action itself, so that both are saved or neither. */
    void record(Actor actor, Project project, ActivityType type, List<Change> changes);

    /** Same as above for something that happened to a task. */
    void record(Actor actor, Task task, ActivityType type, List<Change> changes);

    PageResponse<ActivityResponse> listForProject(Long projectId, ActivityType type, ListQuery query);

    PageResponse<ActivityResponse> listForTask(Long taskId, ActivityType type, ListQuery query);
}
