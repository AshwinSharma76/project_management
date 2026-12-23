package com.example.project_management_backend.feature.project.service.impl;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SearchText;
import com.example.project_management_backend.feature.project.dto.ProjectMemberResponse;
import com.example.project_management_backend.feature.project.dto.ProjectRequest;
import com.example.project_management_backend.feature.project.dto.ProjectResponse;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.project.service.ProjectService;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Two questions decide every action: does the role have the permission, and is this one of the actor's projects?
 * Seeing a project takes being its owner or a member. Changing it, or its team, takes being its owner.
 * PROJECT_VIEW_ALL counts as both for every project.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProjectServiceImpl implements ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final CurrentActorProvider currentActorProvider;

    @Override
    public ProjectResponse create(ProjectRequest request) {
        Actor actor = actorWith(PermissionCode.PROJECT_CREATE);
        requireValidDates(request);
        User owner = findAssignableUser(request.ownerId() == null ? actor.userId() : request.ownerId(), actor);
        ProjectStatus status = request.status() == null ? ProjectStatus.PLANNED : request.status();
        Project project = projectRepository.saveAndFlush(new Project(request.name(), request.description(), owner,
                request.startDate(), request.endDate(), status));
        log.info("Project created: id={}, ownerId={}, byUserId={}", project.getId(), owner.getId(), actor.userId());
        return ProjectResponse.from(project);
    }

    @Transactional(readOnly = true)
    @Override
    public PageResponse<ProjectResponse> list(
            String search, ProjectStatus status, Long ownerId, boolean archived, int page, int size) {
        Actor actor = actorWith(PermissionCode.PROJECT_VIEW);
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return PageResponse.from(projectRepository
                .search(canAccessAll(actor), actor.userId(), archived, status, ownerId,
                        SearchText.toLikePattern(search), pageable)
                .map(ProjectResponse::from));
    }

    @Transactional(readOnly = true)
    @Override
    public ProjectResponse get(Long id) {
        return ProjectResponse.from(findVisible(id, actorWith(PermissionCode.PROJECT_VIEW)));
    }

    @Override
    public ProjectResponse update(Long id, ProjectRequest request) {
        Actor actor = actorWith(PermissionCode.PROJECT_UPDATE);
        Project project = findEditable(id, actor);
        requireValidDates(request);
        boolean sameOwner = request.ownerId() == null || project.isOwnedBy(request.ownerId());
        User owner = sameOwner ? project.getOwner() : findAssignableUser(request.ownerId(), actor);
        ProjectStatus status = request.status() == null ? project.getStatus() : request.status();
        project.update(request.name(), request.description(), owner, request.startDate(), request.endDate(), status);
        projectRepository.saveAndFlush(project);
        log.info("Project updated: id={}, ownerId={}, status={}, byUserId={}",
                id, owner.getId(), status, actor.userId());
        return ProjectResponse.from(project);
    }

    @Override
    public ProjectResponse changeArchived(Long id, boolean archived) {
        Actor actor = actorWith(PermissionCode.PROJECT_ARCHIVE);
        Project project = findManaged(id, actor);
        project.setArchived(archived);
        projectRepository.saveAndFlush(project);
        log.info("Project archive changed: id={}, archived={}, byUserId={}", id, archived, actor.userId());
        return ProjectResponse.from(project);
    }

    @Transactional(readOnly = true)
    @Override
    public List<ProjectMemberResponse> members(Long id) {
        findVisible(id, actorWith(PermissionCode.PROJECT_VIEW));
        return listMembers(id);
    }

    @Override
    public List<ProjectMemberResponse> addMembers(Long id, Set<Long> userIds) {
        Actor actor = actorWith(PermissionCode.PROJECT_MEMBER_MANAGE);
        Project project = findEditable(id, actor);
        for (Long userId : userIds) {
            User user = findAssignableUser(userId, actor);
            if (!memberRepository.existsByProjectIdAndUserId(id, userId)) {
                memberRepository.save(new ProjectMember(project, user));
            }
        }
        memberRepository.flush();
        log.info("Project members added: projectId={}, userIds={}, byUserId={}", id, userIds, actor.userId());
        return listMembers(id);
    }

    @Override
    public void removeMember(Long id, Long userId) {
        Actor actor = actorWith(PermissionCode.PROJECT_MEMBER_MANAGE);
        findEditable(id, actor);
        ProjectMember member = memberRepository.findByProjectIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " is not in the team of project " + id));
        requireSelfOrBelow(member.getUser(), actor);
        memberRepository.delete(member);
        memberRepository.flush();
        log.info("Project member removed: projectId={}, userId={}, byUserId={}", id, userId, actor.userId());
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    private static boolean canAccessAll(Actor actor) {
        return actor.permissions().contains(PermissionCode.PROJECT_VIEW_ALL);
    }

    private Project find(Long id) {
        return projectRepository.findWithOwnerById(id)
                .orElseThrow(() -> new NotFoundException("Project " + id + " was not found"));
    }

    private Project findVisible(Long id, Actor actor) {
        Project project = find(id);
        if (!canAccessAll(actor) && !project.isOwnedBy(actor.userId())
                && !memberRepository.existsByProjectIdAndUserId(id, actor.userId())) {
            throw new AccessDeniedException("You are not part of this project");
        }
        return project;
    }

    private Project findManaged(Long id, Actor actor) {
        Project project = find(id);
        if (!canAccessAll(actor) && !project.isOwnedBy(actor.userId())) {
            throw new AccessDeniedException("Only the project owner can do this");
        }
        return project;
    }

    private Project findEditable(Long id, Actor actor) {
        Project project = findManaged(id, actor);
        if (project.isArchived()) {
            throw new ConflictException("Project is archived. Restore it before changing it.");
        }
        return project;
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
