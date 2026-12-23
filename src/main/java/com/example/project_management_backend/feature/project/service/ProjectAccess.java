package com.example.project_management_backend.feature.project.service;

import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Decides whether a project is one of the actor's projects. Everything inside a project follows the same rule.
 * Seeing takes being its owner or a member, managing takes being its owner. A lead of the project plans its tasks and
 * milestones like the owner, a viewer only reads.
 * PROJECT_VIEW_ALL counts as both for every project.
 */
@Component
@RequiredArgsConstructor
public class ProjectAccess {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;

    public static boolean canAccessAll(Actor actor) {
        return actor.permissions().contains(PermissionCode.PROJECT_VIEW_ALL);
    }

    public static boolean canManage(Project project, Actor actor) {
        return canAccessAll(actor) || project.isOwnedBy(actor.userId());
    }

    public Project findVisible(Long id, Actor actor) {
        Project project = find(id);
        if (!canManage(project, actor) && !memberRepository.existsByProjectIdAndUserId(id, actor.userId())) {
            throw new AccessDeniedException("You are not part of this project");
        }
        return project;
    }

    public Project findManaged(Long id, Actor actor) {
        Project project = find(id);
        if (!canManage(project, actor)) {
            throw new AccessDeniedException("Only the project owner can do this");
        }
        return project;
    }

    public Project findEditable(Long id, Actor actor) {
        Project project = findManaged(id, actor);
        requireNotArchived(project);
        return project;
    }

    /**
     * For tasks and milestones: the owner with the permission, or a lead without it.
     *
     * @return the project, which is not archived
     */
    public Project findPlannable(Long id, Actor actor, String permission) {
        Project project = find(id);
        if (!isLead(project, actor)) {
            actor.requirePermission(permission);
            if (!canManage(project, actor)) {
                throw new AccessDeniedException("Only the project owner or a project lead can do this");
            }
        }
        requireNotArchived(project);
        return project;
    }

    /** @return null for somebody who is not part of the project */
    public ProjectRole roleOf(Project project, Long userId) {
        return project.isOwnedBy(userId) ? ProjectRole.OWNER
                : memberRepository.findRole(project.getId(), userId).orElse(null);
    }

    public boolean isLead(Project project, Actor actor) {
        return roleOf(project, actor.userId()) == ProjectRole.LEAD;
    }

    public void requireNotViewer(Project project, Actor actor) {
        if (!canManage(project, actor) && roleOf(project, actor.userId()) == ProjectRole.VIEWER) {
            throw new AccessDeniedException("Viewers of a project can only read");
        }
    }

    public static void requireNotArchived(Project project) {
        if (project.isArchived()) {
            throw new ConflictException("Project is archived. Restore it before changing it.");
        }
    }

    private Project find(Long id) {
        return projectRepository.findWithOwnerById(id)
                .orElseThrow(() -> new NotFoundException("Project " + id + " was not found"));
    }
}
