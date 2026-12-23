package com.example.project_management_backend.feature.activity.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.activity.dto.ActivityResponse;
import com.example.project_management_backend.feature.activity.dto.Change;
import com.example.project_management_backend.feature.activity.entity.Activity;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.activity.repository.ActivityRepository;
import com.example.project_management_backend.feature.activity.service.ActivityService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Whoever sees a project sees its history. */
@Service
@RequiredArgsConstructor
public class ActivityServiceImpl implements ActivityService {

    private static final SortFields SORT = new SortFields("createdAt,desc", "a.id")
            .value("createdAt", "a.createdAt").text("actor", "a.actor.fullName");

    private final ActivityRepository activityRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final ProjectAccess projectAccess;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Actor actor, Project project, ActivityType type, List<Change> changes) {
        save(actor, project, null, type, changes);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Actor actor, Task task, ActivityType type, List<Change> changes) {
        save(actor, task.getProject(), task, type, changes);
    }

    private void save(Actor actor, Project project, Task task, ActivityType type, List<Change> changes) {
        activityRepository.save(
                new Activity(project, task, userRepository.getReferenceById(actor.userId()), type, changes));
        LiveResource resource = switch (type) {
            case PROJECT_CREATED, PROJECT_UPDATED, PROJECT_ARCHIVED, PROJECT_RESTORED -> LiveResource.PROJECT;
            case MEMBER_ADDED, MEMBER_ROLE_CHANGED, MEMBER_REMOVED -> LiveResource.PROJECT_MEMBER;
            case TASK_CREATED, TASK_UPDATED, TASK_STATUS_CHANGED -> LiveResource.TASK;
            case MILESTONE_CREATED, MILESTONE_UPDATED, MILESTONE_COMPLETED, MILESTONE_REOPENED, MILESTONE_DELETED ->
                    LiveResource.MILESTONE;
            case COMMENT_ADDED, COMMENT_DELETED -> LiveResource.COMMENT;
        };
        livePublisher.publish(LiveEvent.of(resource, task == null ? project.getId() : task.getId())
                .toProject(project.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ActivityResponse> listForProject(Long projectId, ActivityType type, ListQuery query) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.PROJECT_VIEW);
        actor.requirePermission(PermissionCode.TASK_VIEW);
        projectAccess.findVisible(projectId, actor);
        return PageResponse.from(activityRepository
                .search(projectId, null, type, query.pattern(), query.pageable(SORT))
                .map(ActivityResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ActivityResponse> listForTask(Long taskId, ActivityType type, ListQuery query) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.TASK_VIEW);
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new NotFoundException("Task " + taskId + " was not found"));
        projectAccess.findVisible(task.getProject().getId(), actor);
        return PageResponse.from(activityRepository
                .search(task.getProject().getId(), taskId, type, query.pattern(), query.pageable(SORT))
                .map(ActivityResponse::from));
    }
}
