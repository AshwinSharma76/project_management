package com.example.project_management_backend.feature.user.service.impl;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.activity.dto.Change;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.activity.service.ActivityService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.dto.HandoverRequest;
import com.example.project_management_backend.feature.user.dto.OpenWorkResponse;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.example.project_management_backend.feature.user.service.HandoverService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class HandoverServiceImpl implements HandoverService {

    private final UserRepository userRepository;
    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private final ActivityService activityService;
    private final NotificationService notificationService;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    @Transactional(readOnly = true)
    public OpenWorkResponse openWork(Long userId) {
        return find(findLeaving(userId, actor()));
    }

    @Override
    public OpenWorkResponse handOver(Long userId, HandoverRequest request) {
        Actor actor = actor();
        if (request.tasksTo() == null && request.projectsTo() == null && request.teamTo() == null) {
            throw new BadRequestException("Send at least one of tasksTo, projectsTo and teamTo");
        }
        userRepository.lock(userId);
        User leaving = findLeaving(userId, actor);
        if (request.tasksTo() != null) {
            actor.requirePermission(PermissionCode.TASK_UPDATE);
            handOverTasks(leaving, findSuccessor(request.tasksTo(), leaving, actor), actor);
        }
        if (request.projectsTo() != null) {
            actor.requirePermission(PermissionCode.PROJECT_UPDATE);
            handOverProjects(leaving, findSuccessor(request.projectsTo(), leaving, actor), actor);
        }
        if (request.teamTo() != null) {
            actor.requirePermission(PermissionCode.USER_UPDATE);
            handOverTeam(leaving, findActive(request.teamTo(), leaving), actor);
        }
        log.info("Work handed over: userId={}, tasksTo={}, projectsTo={}, teamTo={}, byUserId={}",
                userId, request.tasksTo(), request.projectsTo(), request.teamTo(), actor.userId());
        return find(leaving);
    }

    @Override
    @Transactional(readOnly = true)
    public void requireNothingLeft(User user) {
        OpenWorkResponse work = find(user);
        if (!work.nothingLeft()) {
            throw new ConflictException(user.getFullName() + " still has open work (tasks: " + work.openTasks()
                    + ", projects: " + work.projects().size() + ", people in the team: " + work.team().size()
                    + "). Hand it over first.");
        }
    }

    private OpenWorkResponse find(User user) {
        return OpenWorkResponse.from(taskRepository.findOpenOfUser(user.getId()),
                projectRepository.findByOwnerIdAndArchivedFalseOrderByNameAscIdAsc(user.getId()),
                userRepository.findByManagerIdAndActiveTrueOrderByFullNameAscIdAsc(user.getId()));
    }

    private void handOverTasks(User from, User to, Actor actor) {
        List<Task> tasks = taskRepository.findOpenOfUser(from.getId());
        tasks.stream().map(Task::getProject).distinct().forEach(p -> makeMember(p, to, actor));
        for (Task task : tasks) {
            task.assignTo(to);
            activityService.record(actor, task, ActivityType.TASK_UPDATED,
                    List.of(new Change("assignee", from.getFullName(), to.getFullName())));
        }
        taskRepository.saveAllAndFlush(tasks);
        if (!tasks.isEmpty()) {
            notificationService.tasksHandedOver(actor, to, tasks);
        }
    }

    private void handOverProjects(User from, User to, Actor actor) {
        List<Project> projects = projectRepository.findByOwnerIdAndArchivedFalseOrderByNameAscIdAsc(from.getId());
        Set<Project> withTasks = taskRepository.findOpenOfUser(from.getId()).stream().map(Task::getProject)
                .collect(Collectors.toSet());
        for (Project project : projects) {
            project.changeOwner(to);
            projectRepository.saveAndFlush(project);
            activityService.record(actor, project, ActivityType.PROJECT_UPDATED,
                    List.of(new Change("owner", from.getFullName(), to.getFullName())));
            if (withTasks.contains(project)) {
                makeMember(project, from, actor); // tasks that are not handed over yet need an assignee in the team
            }
            livePublisher.publish(LiveEvent.of(LiveResource.PROJECT, project.getId()).toUsers(from.getId()));
        }
    }

    private void handOverTeam(User from, User to, Actor actor) {
        List<User> team = userRepository.findByManagerIdAndActiveTrueOrderByFullNameAscIdAsc(from.getId());
        for (User user : team) {
            int level = user.getRole().getLevel();
            actor.requireAuthorityOver(level);
            if (to.getRole().getLevel() >= level) {
                throw new ConflictException("The new manager must have a higher role than " + user.getFullName());
            }
            user.changeManager(to);
            livePublisher.publish(LiveEvent.of(LiveResource.USER, user.getId()).toUsers(user.getId())
                    .toPermissionAbove(PermissionCode.USER_VIEW, level));
        }
        userRepository.saveAllAndFlush(team);
        // Requests that wait for a decision move to the other inbox
        livePublisher.publish(LiveEvent.of(LiveResource.LEAVE, null).toUsers(from.getId(), to.getId()));
        livePublisher.publish(
                LiveEvent.of(LiveResource.ATTENDANCE_CORRECTION, null).toUsers(from.getId(), to.getId()));
    }

    /** Tasks can only be assigned to the owner and to members who do more than read. */
    private void makeMember(Project project, User user, Actor actor) {
        if (project.isOwnedBy(user.getId())) {
            return;
        }
        Optional<ProjectMember> member = memberRepository.findForChange(project.getId(), user.getId());
        if (member.isEmpty()) {
            memberRepository.saveAndFlush(new ProjectMember(project, user));
            activityService.record(actor, project, ActivityType.MEMBER_ADDED,
                    List.of(new Change("member", null, user.getFullName()),
                            new Change("projectRole", null, ProjectRole.MEMBER.name())));
        } else if (member.get().getMemberRole() == ProjectRole.VIEWER) {
            member.get().changeRole(ProjectRole.MEMBER);
            memberRepository.saveAndFlush(member.get());
            activityService.record(actor, project, ActivityType.MEMBER_ROLE_CHANGED,
                    List.of(new Change("member", null, user.getFullName()),
                            new Change("projectRole", ProjectRole.VIEWER.name(), ProjectRole.MEMBER.name())));
        }
    }

    private Actor actor() {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.USER_STATUS);
        return actor;
    }

    private User findLeaving(Long id, Actor actor) {
        User user = findUser(id);
        if (user.getRole().isAdministrator()) {
            throw notFound(id);
        }
        actor.requireAuthorityOver(user.getRole().getLevel());
        return user;
    }

    /** Hierarchy rule: work can go to yourself or to somebody below your own level. */
    private User findSuccessor(Long id, User leaving, Actor actor) {
        User user = findActive(id, leaving);
        if (!id.equals(actor.userId())) {
            actor.requireAuthorityOver(user.getRole().getLevel());
        }
        return user;
    }

    private User findActive(Long id, User leaving) {
        if (id.equals(leaving.getId())) {
            throw new BadRequestException("Choose somebody else to take over the work");
        }
        User user = findUser(id);
        if (!user.canSignIn()) {
            throw new ConflictException("User " + id + " is not active");
        }
        return user;
    }

    private User findUser(Long id) {
        return userRepository.findWithRoleById(id).orElseThrow(() -> notFound(id));
    }

    private static NotFoundException notFound(Long id) {
        return new NotFoundException("User " + id + " was not found");
    }
}
