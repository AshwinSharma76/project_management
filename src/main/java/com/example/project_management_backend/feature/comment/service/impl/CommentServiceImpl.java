package com.example.project_management_backend.feature.comment.service.impl;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.activity.service.ActivityService;
import com.example.project_management_backend.feature.comment.dto.CommentRequest;
import com.example.project_management_backend.feature.comment.dto.CommentResponse;
import com.example.project_management_backend.feature.comment.entity.TaskComment;
import com.example.project_management_backend.feature.comment.repository.TaskCommentRepository;
import com.example.project_management_backend.feature.comment.service.CommentService;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everybody who sees the project may read and write comments, given the permission. */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class CommentServiceImpl implements CommentService {

    private final TaskCommentRepository commentRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final ProjectAccess projectAccess;
    private final ActivityService activityService;
    private final NotificationService notificationService;
    private final CurrentActorProvider currentActorProvider;

    @Override
    public CommentResponse add(Long taskId, CommentRequest request) {
        Actor actor = actorWith(PermissionCode.TASK_COMMENT);
        Task task = findTask(taskId);
        Project project = projectAccess.findVisible(task.getProject().getId(), actor);
        ProjectAccess.requireNotArchived(project);
        User author = userRepository.findById(actor.userId()).orElseThrow();
        TaskComment comment = commentRepository.saveAndFlush(new TaskComment(task, author, request.text()));
        activityService.record(actor, task, ActivityType.COMMENT_ADDED, List.of());
        notificationService.commentAdded(actor, task);
        log.info("Comment added: id={}, taskId={}, byUserId={}", comment.getId(), taskId, actor.userId());
        return CommentResponse.from(comment);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> list(Long taskId, int page, int size) {
        Actor actor = actorWith(PermissionCode.TASK_VIEW);
        projectAccess.findVisible(findTask(taskId).getProject().getId(), actor);
        return PageResponse.from(commentRepository
                .findByTaskIdOrderByIdAsc(taskId, PageRequest.of(page, size))
                .map(CommentResponse::from));
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    private Task findTask(Long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Task " + id + " was not found"));
    }
}
