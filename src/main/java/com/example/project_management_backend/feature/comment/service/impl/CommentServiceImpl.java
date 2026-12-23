package com.example.project_management_backend.feature.comment.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.activity.service.ActivityService;
import com.example.project_management_backend.feature.comment.dto.AddCommentRequest;
import com.example.project_management_backend.feature.comment.dto.CommentRequest;
import com.example.project_management_backend.feature.comment.dto.CommentResponse;
import com.example.project_management_backend.feature.comment.entity.TaskComment;
import com.example.project_management_backend.feature.comment.repository.TaskCommentRepository;
import com.example.project_management_backend.feature.comment.service.CommentService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everybody who sees the project reads comments; everybody but its viewers writes them, given the permission. */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class CommentServiceImpl implements CommentService {

    private static final SortFields SORT = new SortFields("createdAt", "c.id")
            .value("createdAt", "c.createdAt").text("author", "c.author.fullName");

    private final TaskCommentRepository commentRepository;
    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectAccess projectAccess;
    private final ActivityService activityService;
    private final NotificationService notificationService;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    public CommentResponse add(Long taskId, AddCommentRequest request) {
        Actor actor = actorWith(PermissionCode.TASK_COMMENT);
        Task task = findTask(taskId);
        requireMayWrite(task, actor);
        TaskComment repliedTo = request.parentId() == null ? null : findRepliedTo(request.parentId(), taskId);
        List<User> mentions = findMentioned(request.mentionedUserIds(), task);
        User author = userRepository.findById(actor.userId()).orElseThrow();
        TaskComment comment = new TaskComment(task, author, request.text());
        if (repliedTo != null) {
            comment.setParent(repliedTo.getParent() == null ? repliedTo : repliedTo.getParent());
        }
        comment.setMentions(mentions);
        commentRepository.saveAndFlush(comment);
        activityService.record(actor, task, ActivityType.COMMENT_ADDED, List.of());
        notificationService.commentAdded(comment, repliedTo == null ? null : repliedTo.getAuthor());
        log.info("Comment added: id={}, taskId={}, parentId={}, byUserId={}",
                comment.getId(), taskId, request.parentId(), actor.userId());
        return CommentResponse.from(comment, List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> list(Long taskId, ListQuery query) {
        Actor actor = actorWith(PermissionCode.TASK_VIEW);
        projectAccess.findVisible(findTask(taskId).getProject().getId(), actor);
        Page<TaskComment> threads = commentRepository
                .searchThreads(taskId, query.pattern(), query.pageable(SORT));
        Map<Long, List<CommentResponse>> replies = threads.isEmpty() ? Map.of() : commentRepository
                .findByParentIdInAndDeletedAtIsNullOrderByIdAsc(threads.map(TaskComment::getId).getContent())
                .stream().map(r -> CommentResponse.from(r, List.of()))
                .collect(Collectors.groupingBy(CommentResponse::parentId));
        return PageResponse.from(threads
                .map(c -> CommentResponse.from(c, replies.getOrDefault(c.getId(), List.of()))));
    }

    @Override
    public CommentResponse edit(Long id, CommentRequest request) {
        Actor actor = actorWith(PermissionCode.TASK_COMMENT);
        TaskComment comment = findOwn(id, actor);
        Set<Long> before = comment.getMentions().stream().map(User::getId).collect(Collectors.toSet());
        // Whoever was mentioned before may have left the team since
        List<User> mentions = findMentioned(request.mentionedUserIds().stream()
                .filter(userId -> !before.contains(userId)).collect(Collectors.toSet()), comment.getTask());
        List<User> all = new ArrayList<>(mentions);
        comment.getMentions().stream().filter(u -> request.mentionedUserIds().contains(u.getId())).forEach(all::add);
        if (!comment.getText().equals(request.text()) || all.size() != before.size() || !mentions.isEmpty()) {
            comment.edit(request.text());
            comment.setMentions(all);
            commentRepository.saveAndFlush(comment);
            tell(comment);
            notificationService.mentioned(comment, mentions);
        }
        log.info("Comment edited: id={}, byUserId={}", id, actor.userId());
        return CommentResponse.from(comment, repliesOf(comment));
    }

    @Override
    public void delete(Long id) {
        Actor actor = actorWith(PermissionCode.TASK_COMMENT);
        TaskComment comment = findOwn(id, actor);
        comment.delete();
        commentRepository.saveAndFlush(comment);
        activityService.record(actor, comment.getTask(), ActivityType.COMMENT_DELETED, List.of());
        log.info("Comment deleted: id={}, taskId={}, byUserId={}", id, comment.getTask().getId(), actor.userId());
    }

    private List<CommentResponse> repliesOf(TaskComment comment) {
        return commentRepository.findByParentIdInAndDeletedAtIsNullOrderByIdAsc(List.of(comment.getId())).stream()
                .map(r -> CommentResponse.from(r, List.of())).toList();
    }

    private void tell(TaskComment comment) {
        Task task = comment.getTask();
        livePublisher.publish(LiveEvent.of(LiveResource.COMMENT, task.getId()).toProject(task.getProject().getId()));
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    private void requireMayWrite(Task task, Actor actor) {
        Project project = projectAccess.findVisible(task.getProject().getId(), actor);
        projectAccess.requireNotViewer(project, actor);
        ProjectAccess.requireNotArchived(project);
    }

    private TaskComment findOwn(Long id, Actor actor) {
        TaskComment comment = commentRepository.findAndLock(id).filter(c -> c.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException("Comment " + id + " was not found"));
        requireMayWrite(comment.getTask(), actor);
        if (!comment.getAuthor().getId().equals(actor.userId())) {
            throw new AccessDeniedException("Only the author can change a comment");
        }
        return comment;
    }

    private TaskComment findRepliedTo(Long id, Long taskId) {
        return commentRepository.findById(id)
                .filter(c -> c.getTask().getId().equals(taskId) && c.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException("Comment " + id + " was not found in task " + taskId));
    }

    private List<User> findMentioned(Set<Long> userIds, Task task) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        List<User> users = userRepository.findWithRoleByIdIn(
                projectRepository.findParticipants(task.getProject().getId(), userIds)).stream()
                .filter(User::canSignIn).toList();
        if (users.size() != userIds.size()) {
            throw new ConflictException("Only active users of this project can be mentioned");
        }
        return users;
    }

    private Task findTask(Long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Task " + id + " was not found"));
    }
}
