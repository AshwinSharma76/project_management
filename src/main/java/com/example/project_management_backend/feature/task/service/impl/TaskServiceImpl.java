package com.example.project_management_backend.feature.task.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.activity.dto.Change;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.activity.service.ActivityService;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.project.entity.Milestone;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.repository.MilestoneRepository;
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
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Whoever sees a project sees its tasks; whoever manages it manages them. See {@link ProjectAccess}. */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class TaskServiceImpl implements TaskService {

    private static final SortFields SORT = sortFields("createdAt,desc").text("assignee", "a.fullName");
    private static final SortFields MY_SORT = sortFields("dueDate").text("project", "p.name");

    private final TaskRepository taskRepository;
    private final ProjectMemberRepository memberRepository;
    private final MilestoneRepository milestoneRepository;
    private final UserRepository userRepository;
    private final ProjectAccess projectAccess;
    private final ActivityService activityService;
    private final NotificationService notificationService;
    private final CurrentActorProvider currentActorProvider;

    @Override
    public TaskResponse create(Long projectId, TaskRequest request) {
        Actor actor = actorWith(PermissionCode.TASK_VIEW);
        Project project = projectAccess.findPlannable(projectId, actor, PermissionCode.TASK_CREATE);
        User assignee = request.assigneeId() == null ? null : findAssignee(request.assigneeId(), project);
        TaskPriority priority = request.priority() == null ? TaskPriority.MEDIUM : request.priority();
        User creator = userRepository.findById(actor.userId()).orElseThrow();
        Task task = new Task(project, creator, request.title(), request.description(), priority, assignee,
                request.dueDate());
        task.setMilestone(findMilestone(request.milestoneId(), project));
        taskRepository.saveAndFlush(task);
        List<Change> changes = new ArrayList<>();
        Change.compareUsers(changes, "assignee", null, assignee);
        activityService.record(actor, task, ActivityType.TASK_CREATED, changes);
        if (assignee != null) {
            notificationService.taskAssigned(actor, task);
        }
        log.info("Task created: id={}, projectId={}, assigneeId={}, byUserId={}",
                task.getId(), projectId, request.assigneeId(), actor.userId());
        return TaskResponse.from(task);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> list(Long projectId, TaskStatus status, TaskPriority priority, Long assigneeId,
            Long milestoneId,
            ListQuery query) {
        projectAccess.findVisible(projectId, actorWith(PermissionCode.TASK_VIEW));
        return PageResponse.from(taskRepository
                .search(projectId, status, priority, assigneeId, milestoneId, query.pattern(), query.pageable(SORT))
                .map(TaskResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> listMine(TaskStatus status, TaskPriority priority, ListQuery query) {
        Actor actor = actorWith(PermissionCode.TASK_VIEW);
        return PageResponse.from(taskRepository
                .findAssignedTo(actor.userId(), ProjectAccess.canAccessAll(actor), status, priority,
                        query.pattern(), query.pageable(MY_SORT))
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
        Actor actor = actorWith(PermissionCode.TASK_VIEW);
        Task task = find(id);
        Project project = projectAccess.findPlannable(task.getProject().getId(), actor,
                PermissionCode.TASK_UPDATE);
        User assignee = null;
        if (request.assigneeId() != null) {
            // An unchanged assignee stays valid even if the account was deactivated meanwhile
            assignee = task.isAssignedTo(request.assigneeId())
                    ? task.getAssignee() : findAssignee(request.assigneeId(), project);
        }
        TaskPriority priority = request.priority() == null ? task.getPriority() : request.priority();
        List<Change> changes = new ArrayList<>();
        Change.compare(changes, "title", task.getTitle(), request.title());
        Change.compareLongText(changes, "description", task.getDescription(), request.description());
        Change.compare(changes, "priority", task.getPriority(), priority);
        Change.compareUsers(changes, "assignee", task.getAssignee(), assignee);
        Change.compare(changes, "dueDate", task.getDueDate(), request.dueDate());
        Milestone milestone = findMilestone(request.milestoneId(), project);
        Change.compare(changes, "milestone", task.getMilestone() == null ? null : task.getMilestone().getName(),
                milestone == null ? null : milestone.getName());
        boolean newAssignee = assignee != null && !task.isAssignedTo(assignee.getId());
        task.update(request.title(), request.description(), priority, assignee, request.dueDate());
        task.setMilestone(milestone);
        taskRepository.saveAndFlush(task);
        if (!changes.isEmpty()) {
            activityService.record(actor, task, ActivityType.TASK_UPDATED, changes);
        }
        if (newAssignee) {
            notificationService.taskAssigned(actor, task);
        }
        log.info("Task updated: id={}, assigneeId={}, byUserId={}", id, request.assigneeId(), actor.userId());
        return TaskResponse.from(task);
    }

    @Override
    public TaskResponse changeStatus(Long id, TaskStatus status) {
        Actor actor = actorWith(PermissionCode.TASK_VIEW);
        Task task = find(id);
        Project project = projectAccess.findVisible(task.getProject().getId(), actor);
        if (!projectAccess.isLead(project, actor)) {
            actor.requirePermission(PermissionCode.TASK_STATUS);
            projectAccess.requireNotViewer(project, actor);
            if (!task.isAssignedTo(actor.userId()) && !ProjectAccess.canManage(project, actor)) {
                throw new AccessDeniedException(
                        "Only the assignee, the project owner or a project lead can change the status");
            }
        }
        ProjectAccess.requireNotArchived(project);
        TaskStatus old = task.getStatus();
        task.changeStatus(status);
        List<Change> changes = new ArrayList<>();
        Change.compare(changes, "status", old, status);
        if (old == TaskStatus.DONE && status != TaskStatus.DONE && task.getAssignee() != null) {
            // Finished tasks keep the assignee, who may have left the project or only read since then
            ProjectRole role = projectAccess.roleOf(project, task.getAssignee().getId());
            if (role == null || role == ProjectRole.VIEWER) {
                Change.compareUsers(changes, "assignee", task.getAssignee(), null);
                task.unassign();
            }
        }
        taskRepository.saveAndFlush(task);
        if (!changes.isEmpty()) {
            activityService.record(actor, task, ActivityType.TASK_STATUS_CHANGED, changes);
        }
        log.info("Task status changed: id={}, {}->{}, byUserId={}", id, old, status, actor.userId());
        return TaskResponse.from(task);
    }

    private static SortFields sortFields(String usual) {
        return new SortFields(usual, "t.id").text("title", "t.title")
                .constant("status", "t.status", TaskStatus.values())
                .constant("priority", "t.priority", TaskPriority.values()).optional("dueDate", "t.dueDate")
                .value("createdAt", "t.createdAt").value("updatedAt", "t.updatedAt");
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

    /** @param id may be null */
    private Milestone findMilestone(Long id, Project project) {
        return id == null ? null : milestoneRepository.findById(id)
                .filter(m -> m.getProject().getId().equals(project.getId()))
                .orElseThrow(() -> new NotFoundException("Milestone " + id + " was not found in this project"));
    }

    private User findAssignee(Long userId, Project project) {
        User user = userRepository.findWithRoleById(userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found"));
        if (!project.isOwnedBy(userId)) {
            ProjectMember member = memberRepository.findAndLock(project.getId(), userId).orElseThrow(
                    () -> new ConflictException("User " + userId + " is not in the team of this project"));
            if (member.getMemberRole() == ProjectRole.VIEWER) {
                throw new ConflictException("User " + userId + " is only a viewer of this project");
            }
        }
        if (!user.canSignIn()) {
            throw new ConflictException("User " + userId + " is not active");
        }
        return user;
    }
}
