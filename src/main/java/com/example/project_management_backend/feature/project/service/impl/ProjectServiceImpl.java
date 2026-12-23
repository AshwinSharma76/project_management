package com.example.project_management_backend.feature.project.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.activity.dto.Change;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.activity.service.ActivityService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.project.dto.ProjectMemberResponse;
import com.example.project_management_backend.feature.project.dto.ProjectRequest;
import com.example.project_management_backend.feature.project.dto.ProjectResponse;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.project.service.ProjectService;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Two questions decide every action: does the role have the permission, and is this one of the actor's projects?
 * {@link ProjectAccess} answers the second one.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProjectServiceImpl implements ProjectService {

    private static final SortFields SORT = new SortFields("createdAt,desc", "p.id")
            .text("name", "p.name").constant("status", "p.status", ProjectStatus.values()).text("owner", "o.fullName")
            .optional("startDate", "p.startDate").optional("endDate", "p.endDate")
            .value("createdAt", "p.createdAt").value("updatedAt", "p.updatedAt");
    private static final SortFields MEMBER_SORT = new SortFields("fullName", "m.id")
            .text("fullName", "u.fullName").text("username", "u.username").value("role", "u.role.level")
            .value("addedAt", "m.addedAt");

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final TaskRepository taskRepository;
    private final ProjectAccess projectAccess;
    private final ActivityService activityService;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    public ProjectResponse create(ProjectRequest request) {
        Actor actor = actorWith(PermissionCode.PROJECT_CREATE);
        requireValidDates(request);
        User owner = findAssignableUser(request.ownerId() == null ? actor.userId() : request.ownerId(), actor);
        ProjectStatus status = request.status() == null ? ProjectStatus.PLANNED : request.status();
        Project project = projectRepository.saveAndFlush(new Project(request.name(), request.description(), owner,
                request.startDate(), request.endDate(), status));
        activityService.record(actor, project, ActivityType.PROJECT_CREATED, List.of());
        log.info("Project created: id={}, ownerId={}, byUserId={}", project.getId(), owner.getId(), actor.userId());
        return ProjectResponse.from(project);
    }

    @Transactional(readOnly = true)
    @Override
    public PageResponse<ProjectResponse> list(
            ProjectStatus status, Long ownerId, boolean archived, ListQuery query) {
        Actor actor = actorWith(PermissionCode.PROJECT_VIEW);
        return PageResponse.from(projectRepository
                .search(ProjectAccess.canAccessAll(actor), actor.userId(), archived, status, ownerId,
                        query.pattern(), query.pageable(SORT))
                .map(ProjectResponse::from));
    }

    @Transactional(readOnly = true)
    @Override
    public ProjectResponse get(Long id) {
        return ProjectResponse.from(projectAccess.findVisible(id, actorWith(PermissionCode.PROJECT_VIEW)));
    }

    @Override
    public ProjectResponse update(Long id, ProjectRequest request) {
        Actor actor = actorWith(PermissionCode.PROJECT_UPDATE);
        Project project = projectAccess.findEditable(id, actor);
        requireValidDates(request);
        User oldOwner = project.getOwner();
        boolean sameOwner = request.ownerId() == null || project.isOwnedBy(request.ownerId());
        User owner = sameOwner ? project.getOwner() : findAssignableUser(request.ownerId(), actor);
        ProjectStatus status = request.status() == null ? project.getStatus() : request.status();
        List<Change> changes = new ArrayList<>();
        Change.compare(changes, "name", project.getName(), request.name());
        Change.compareLongText(changes, "description", project.getDescription(), request.description());
        Change.compareUsers(changes, "owner", oldOwner, owner);
        Change.compare(changes, "startDate", project.getStartDate(), request.startDate());
        Change.compare(changes, "endDate", project.getEndDate(), request.endDate());
        Change.compare(changes, "status", project.getStatus(), status);
        project.update(request.name(), request.description(), owner, request.startDate(), request.endDate(), status);
        projectRepository.saveAndFlush(project);
        log.info("Project updated: id={}, ownerId={}, status={}, byUserId={}",
                id, owner.getId(), status, actor.userId());
        if (!changes.isEmpty()) {
            activityService.record(actor, project, ActivityType.PROJECT_UPDATED, changes);
        }
        if (!sameOwner) {
            // Whoever lost the project is no longer among those who can open it
            livePublisher.publish(LiveEvent.of(LiveResource.PROJECT, id).toUsers(oldOwner.getId()));
        }
        if (!sameOwner && !memberRepository.existsByProjectIdAndUserId(id, oldOwner.getId())) {
            unassignOpenTasks(id, oldOwner, actor);
        }
        return ProjectResponse.from(project);
    }

    @Override
    public ProjectResponse changeArchived(Long id, boolean archived) {
        Actor actor = actorWith(PermissionCode.PROJECT_ARCHIVE);
        Project project = projectAccess.findManaged(id, actor);
        if (project.isArchived() != archived) {
            activityService.record(actor, project,
                    archived ? ActivityType.PROJECT_ARCHIVED : ActivityType.PROJECT_RESTORED, List.of());
        }
        project.setArchived(archived);
        projectRepository.saveAndFlush(project);
        log.info("Project archive changed: id={}, archived={}, byUserId={}", id, archived, actor.userId());
        return ProjectResponse.from(project);
    }

    @Transactional(readOnly = true)
    @Override
    public PageResponse<ProjectMemberResponse> members(Long id, ListQuery query) {
        projectAccess.findVisible(id, actorWith(PermissionCode.PROJECT_VIEW));
        return PageResponse.from(memberRepository.search(id, query.pattern(), query.pageable(MEMBER_SORT))
                .map(ProjectMemberResponse::from));
    }

    @Override
    public List<ProjectMemberResponse> addMembers(Long id, Set<Long> userIds) {
        Actor actor = actorWith(PermissionCode.PROJECT_MEMBER_MANAGE);
        Project project = projectAccess.findEditable(id, actor);
        for (Long userId : userIds) {
            User user = findAssignableUser(userId, actor);
            if (!memberRepository.existsByProjectIdAndUserId(id, userId)) {
                memberRepository.save(new ProjectMember(project, user));
                activityService.record(actor, project, ActivityType.MEMBER_ADDED,
                        List.of(new Change("member", null, user.getFullName())));
            }
        }
        memberRepository.flush();
        log.info("Project members added: projectId={}, userIds={}, byUserId={}", id, userIds, actor.userId());
        return listMembers(id);
    }

    @Override
    public void removeMember(Long id, Long userId) {
        Actor actor = actorWith(PermissionCode.PROJECT_MEMBER_MANAGE);
        Project project = projectAccess.findEditable(id, actor);
        ProjectMember member = memberRepository.findByProjectIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " is not in the team of project " + id));
        requireSelfOrBelow(member.getUser(), actor);
        memberRepository.delete(member);
        memberRepository.flush();
        activityService.record(actor, project, ActivityType.MEMBER_REMOVED,
                List.of(new Change("member", member.getUser().getFullName(), null)));
        livePublisher.publish(LiveEvent.of(LiveResource.PROJECT, id).toUsers(userId));
        if (!project.isOwnedBy(userId)) {
            unassignOpenTasks(id, member.getUser(), actor);
        }
        log.info("Project member removed: projectId={}, userId={}, byUserId={}", id, userId, actor.userId());
    }

    /** For somebody who left the project. Finished tasks keep their assignee as a record of who did the work. */
    private void unassignOpenTasks(Long projectId, User user, Actor actor) {
        List<Task> tasks = taskRepository.findOpenAndLock(projectId, user.getId());
        for (Task task : tasks) {
            task.unassign();
            activityService.record(actor, task, ActivityType.TASK_UPDATED,
                    List.of(new Change("assignee", user.getFullName(), null)));
        }
        if (!tasks.isEmpty()) {
            log.info("Open tasks left without assignee: projectId={}, oldAssigneeId={}, count={}",
                    projectId, user.getId(), tasks.size());
        }
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    /** Hierarchy rule: work can go to yourself or to somebody below your own level. */
    private User findAssignableUser(Long userId, Actor actor) {
        User user = userRepository.findWithRoleById(userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found"));
        requireSelfOrBelow(user, actor);
        if (!user.canSignIn()) {
            throw new ConflictException("User " + userId + " is not active");
        }
        return user;
    }

    private static void requireSelfOrBelow(User user, Actor actor) {
        if (!user.getId().equals(actor.userId())) {
            actor.requireAuthorityOver(user.getRole().getLevel());
        }
    }

    private List<ProjectMemberResponse> listMembers(Long id) {
        return memberRepository.findByProjectIdOrderByUserFullNameAscIdAsc(id).stream()
                .map(ProjectMemberResponse::from)
                .toList();
    }

    private static void requireValidDates(ProjectRequest request) {
        if (request.startDate() != null && request.endDate() != null
                && request.endDate().isBefore(request.startDate())) {
            throw new BadRequestException("End date cannot be before start date");
        }
    }
}
