package com.example.project_management_backend.feature.task.service.impl;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SearchText;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.dto.TaskRequest;
import com.example.project_management_backend.feature.task.dto.TaskResponse;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.enums.TaskPriority;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.task.service.TaskService;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Whoever sees a project sees its tasks; whoever manages it manages them. See {@link ProjectAccess}. */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class TaskServiceImpl implements TaskService {

    private final TaskRepository taskRepository;
    private final ProjectMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final ProjectAccess projectAccess;
    private final CurrentActorProvider currentActorProvider;

    @Override
    public TaskResponse create(Long projectId, TaskRequest request) {
        Actor actor = actorWith(PermissionCode.TASK_CREATE);
        Project project = projectAccess.findEditable(projectId, actor);
        User assignee = request.assigneeId() == null ? null : findAssignee(request.assigneeId(), project);
        TaskPriority priority = request.priority() == null ? TaskPriority.MEDIUM : request.priority();
        User creator = userRepository.findById(actor.userId()).orElseThrow();
        Task task = taskRepository.saveAndFlush(new Task(project, creator, request.title(), request.description(),
                priority, assignee, request.dueDate()));
        log.info("Task created: id={}, projectId={}, assigneeId={}, byUserId={}",
                task.getId(), projectId, request.assigneeId(), actor.userId());
        return TaskResponse.from(task);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> list(Long projectId, String search, TaskStatus status, TaskPriority priority,
            Long assigneeId, int page, int size) {
        projectAccess.findVisible(projectId, actorWith(PermissionCode.TASK_VIEW));
        return PageResponse.from(taskRepository
                .search(projectId, status, priority, assigneeId, SearchText.toLikePattern(search),
                        PageRequest.of(page, size))
                .map(TaskResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> listMine(TaskStatus status, int page, int size) {
        Actor actor = actorWith(PermissionCode.TASK_VIEW);
        return PageResponse.from(taskRepository
                .findAssignedTo(actor.userId(), ProjectAccess.canAccessAll(actor), status, PageRequest.of(page, size))
                .map(TaskResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public TaskResponse get(Long id) {
        Actor actor = actorWith(PermissionCode.TASK_VIEW);
        Task task = find(id);
        projectAccess.findVisible(task.getProject().getId(), actor);
        return TaskResponse.from(task);
    }

    @Override
    public TaskResponse update(Long id, TaskRequest request) {
        Actor actor = actorWith(PermissionCode.TASK_UPDATE);
        Task task = find(id);
        Project project = projectAccess.findEditable(task.getProject().getId(), actor);
        User assignee = null;
        if (request.assigneeId() != null) {
            // An unchanged assignee stays valid even if the account was deactivated meanwhile
            assignee = task.isAssignedTo(request.assigneeId())
                    ? task.getAssignee() : findAssignee(request.assigneeId(), project);
        }
        TaskPriority priority = request.priority() == null ? task.getPriority() : request.priority();
        task.update(request.title(), request.description(), priority, assignee, request.dueDate());
        taskRepository.saveAndFlush(task);
        log.info("Task updated: id={}, assigneeId={}, byUserId={}", id, request.assigneeId(), actor.userId());
        return TaskResponse.from(task);
    }

    @Override
    public TaskResponse changeStatus(Long id, TaskStatus status) {
        Actor actor = actorWith(PermissionCode.TASK_STATUS);
        Task task = find(id);
        Project project = projectAccess.findVisible(task.getProject().getId(), actor);
        if (!task.isAssignedTo(actor.userId()) && !ProjectAccess.canManage(project, actor)) {
            throw new AccessDeniedException("Only the assignee or the project owner can change the status");
        }
        ProjectAccess.requireNotArchived(project);
        TaskStatus old = task.getStatus();
        task.changeStatus(status);
        taskRepository.saveAndFlush(task);
        log.info("Task status changed: id={}, {}->{}, byUserId={}", id, old, status, actor.userId());
        return TaskResponse.from(task);
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    private Task find(Long id) {
        return taskRepository.findWithDetailsById(id)
                .orElseThrow(() -> new NotFoundException("Task " + id + " was not found"));
    }

    private User findAssignee(Long userId, Project project) {
        User user = userRepository.findWithRoleById(userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found"));
        if (!project.isOwnedBy(userId) && !memberRepository.existsByProjectIdAndUserId(project.getId(), userId)) {
            throw new ConflictException("User " + userId + " is not in the team of this project");
        }
        if (!user.canSignIn()) {
            throw new ConflictException("User " + userId + " is not active");
        }
        return user;
    }
}
