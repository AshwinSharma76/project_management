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
import com.example.project_management_backend.feature.chat.repository.ChatRoomRepository;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.project.dto.CopyProjectRequest;
import com.example.project_management_backend.feature.project.dto.CopyProjectResponse;
import com.example.project_management_backend.feature.project.dto.ProjectMemberResponse;
import com.example.project_management_backend.feature.project.dto.ProjectRequest;
import com.example.project_management_backend.feature.project.dto.ProjectResponse;
import com.example.project_management_backend.feature.project.entity.Milestone;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.project.repository.MilestoneRepository;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.project.service.ProjectService;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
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

    private static final int MAX_COPIED_TASKS = 500;
    private static final SortFields SORT = new SortFields("createdAt,desc", "p.id")
            .text("name", "p.name").constant("status", "p.status", ProjectStatus.values()).text("owner", "o.fullName")
            .optional("startDate", "p.startDate").optional("endDate", "p.endDate")
            .value("createdAt", "p.createdAt").value("updatedAt", "p.updatedAt");
    private static final SortFields MEMBER_SORT = new SortFields("fullName", "m.id")
            .text("fullName", "u.fullName").text("username", "u.username").value("role", "u.role.level")
            .constant("projectRole", "m.memberRole", ProjectRole.values()).value("addedAt", "m.addedAt");

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final TaskRepository taskRepository;
    private final MilestoneRepository milestoneRepository;
    private final ChatRoomRepository chatRoomRepository;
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
        chatRoomRepository.addForProject(project.getId());
        activityService.record(actor, project, ActivityType.PROJECT_CREATED, List.of());
        log.info("Project created: id={}, ownerId={}, byUserId={}", project.getId(), owner.getId(), actor.userId());
        return response(project, actor);
    }

    @Transactional(readOnly = true)
    @Override
    public PageResponse<ProjectResponse> list(
            ProjectStatus status, Long ownerId, boolean archived, ListQuery query) {
        Actor actor = actorWith(PermissionCode.PROJECT_VIEW);
        Page<Project> page = projectRepository.search(ProjectAccess.canAccessAll(actor), actor.userId(), archived,
                status, ownerId, query.pattern(), query.pageable(SORT));
        Map<Long, ProjectRole> roles = page.isEmpty() ? Map.of() : memberRepository
                .findByUserIdAndProjectIdIn(actor.userId(), page.map(Project::getId).getContent()).stream()
                .collect(Collectors.toMap(m -> m.getProject().getId(), ProjectMember::getMemberRole));
        return PageResponse.from(page.map(p -> ProjectResponse.from(p,
                p.isOwnedBy(actor.userId()) ? ProjectRole.OWNER : roles.get(p.getId()))));
    }

    @Transactional(readOnly = true)
    @Override
    public ProjectResponse get(Long id) {
        Actor actor = actorWith(PermissionCode.PROJECT_VIEW);
        return response(projectAccess.findVisible(id, actor), actor);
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
        if (!sameOwner && !worksOn(project, oldOwner)) {
            unassignOpenTasks(id, oldOwner, actor);
        }
        return response(project, actor);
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
        return response(project, actor);
    }

    @Transactional(readOnly = true)
    @Override
    public PageResponse<ProjectMemberResponse> members(Long id, ListQuery query) {
        projectAccess.findVisible(id, actorWith(PermissionCode.PROJECT_VIEW));
        return PageResponse.from(memberRepository.search(id, query.pattern(), query.pageable(MEMBER_SORT))
                .map(ProjectMemberResponse::from));
    }

    @Override
    public List<ProjectMemberResponse> addMembers(Long id, Set<Long> userIds, ProjectRole role) {
        requireTeamRole(role);
        Actor actor = actorWith(PermissionCode.PROJECT_MEMBER_MANAGE);
        Project project = projectAccess.findEditable(id, actor);
        for (Long userId : userIds) {
            User user = findAssignableUser(userId, actor);
            if (!memberRepository.existsByProjectIdAndUserId(id, userId)) {
                memberRepository.save(new ProjectMember(project, user, role));
                activityService.record(actor, project, ActivityType.MEMBER_ADDED,
                        List.of(new Change("member", null, user.getFullName()),
                                new Change("projectRole", null, role.name())));
            }
        }
        memberRepository.flush();
        log.info("Project members added: projectId={}, userIds={}, role={}, byUserId={}",
                id, userIds, role, actor.userId());
        return listMembers(id);
    }

    @Override
    public void removeMember(Long id, Long userId) {
        Actor actor = actorWith(PermissionCode.PROJECT_MEMBER_MANAGE);
        Project project = projectAccess.findEditable(id, actor);
        ProjectMember member = findMember(id, userId);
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

    @Override
    public ProjectMemberResponse changeMemberRole(Long id, Long userId, ProjectRole role) {
        requireTeamRole(role);
        Actor actor = actorWith(PermissionCode.PROJECT_MEMBER_MANAGE);
        Project project = projectAccess.findEditable(id, actor);
        ProjectMember member = findMember(id, userId);
        requireSelfOrBelow(member.getUser(), actor);
        ProjectRole old = member.getMemberRole();
        if (old != role) {
            member.changeRole(role);
            memberRepository.saveAndFlush(member);
            activityService.record(actor, project, ActivityType.MEMBER_ROLE_CHANGED,
                    List.of(new Change("member", null, member.getUser().getFullName()),
                            new Change("projectRole", old.name(), role.name())));
            if (!project.isOwnedBy(userId) && role == ProjectRole.VIEWER) {
                unassignOpenTasks(id, member.getUser(), actor);
            }
        }
        log.info("Project member role changed: projectId={}, userId={}, {}->{}, byUserId={}",
                id, userId, old, role, actor.userId());
        return ProjectMemberResponse.from(member);
    }

    @Override
    public CopyProjectResponse copy(Long id, CopyProjectRequest request) {
        Actor actor = actorWith(PermissionCode.PROJECT_CREATE);
        actor.requirePermission(PermissionCode.PROJECT_VIEW);
        if (request.includeTasks()) {
            actor.requirePermission(PermissionCode.TASK_VIEW);
        }
        if (request.startDate() != null
                && (request.startDate().getYear() < 2000 || request.startDate().getYear() > 2100)) {
            throw new BadRequestException("The start date must be between 2000 and 2100");
        }
        Project source = projectAccess.findVisible(id, actor);
        User owner = findAssignableUser(request.ownerId() == null ? actor.userId() : request.ownerId(), actor);
        Long days = request.startDate() == null || source.getStartDate() == null ? null
                : ChronoUnit.DAYS.between(source.getStartDate(), request.startDate());
        Project copy = projectRepository.saveAndFlush(new Project(request.name(), source.getDescription(), owner,
                request.startDate(), moved(source.getEndDate(), days), ProjectStatus.PLANNED));
        chatRoomRepository.addForProject(copy.getId());

        Map<Long, Milestone> milestones = new LinkedHashMap<>();
        for (Milestone m : milestoneRepository.findByProjectIdOrderByIdAsc(id)) {
            milestones.put(m.getId(), new Milestone(copy, m.getName(), m.getDescription(),
                    moved(m.getDueDate(), days)));
        }
        milestoneRepository.saveAll(milestones.values());

        List<Task> tasks = !request.includeTasks() ? List.of() : taskRepository.findByProjectIdOrderByIdAsc(id);
        if (tasks.size() > MAX_COPIED_TASKS) {
            throw new ConflictException("Projects with more than " + MAX_COPIED_TASKS + " tasks cannot be copied");
        }
        User creator = userRepository.findById(actor.userId()).orElseThrow();
        taskRepository.saveAll(tasks.stream().map(t -> {
            Task task = new Task(copy, creator, t.getTitle(), t.getDescription(), t.getPriority(), null,
                    moved(t.getDueDate(), days));
            task.setMilestone(t.getMilestone() == null ? null : milestones.get(t.getMilestone().getId()));
            return task;
        }).toList());

        int members = 0;
        List<UserSummary> skipped = new ArrayList<>();
        for (ProjectMember m : !request.includeMembers() ? List.<ProjectMember>of()
                : memberRepository.findByProjectIdOrderByUserFullNameAscIdAsc(id)) {
            User user = m.getUser();
            if (user.canSignIn() && (user.getId().equals(actor.userId())
                    || user.getRole().getLevel() > actor.level())) {
                memberRepository.save(new ProjectMember(copy, user, m.getMemberRole()));
                members++;
            } else {
                skipped.add(UserSummary.from(user));
            }
        }
        memberRepository.flush();
        activityService.record(actor, copy, ActivityType.PROJECT_CREATED,
                List.of(new Change("copiedFrom", null, source.getName())));
        log.info("Project copied: id={}, fromId={}, tasks={}, members={}, byUserId={}",
                copy.getId(), id, tasks.size(), members, actor.userId());
        return new CopyProjectResponse(response(copy, actor), milestones.size(), tasks.size(), members, skipped);
    }

    /** @param days null when there is nothing to count from */
    private static LocalDate moved(LocalDate date, Long days) {
        return date == null || days == null ? null : date.plusDays(days);
    }

    private ProjectResponse response(Project project, Actor actor) {
        return ProjectResponse.from(project, projectAccess.roleOf(project, actor.userId()));
    }

    /** Whether tasks of this project can be assigned to the user. */
    private boolean worksOn(Project project, User user) {
        ProjectRole role = projectAccess.roleOf(project, user.getId());
        return role != null && role != ProjectRole.VIEWER;
    }

    private ProjectMember findMember(Long id, Long userId) {
        return memberRepository.findForChange(id, userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " is not in the team of project " + id));
    }

    private static void requireTeamRole(ProjectRole role) {
        if (role == ProjectRole.OWNER) {
            throw new BadRequestException("The owner is set with ownerId of the project, not as a role in the team");
        }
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
