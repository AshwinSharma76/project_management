package com.example.project_management_backend.feature.project.service;

import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Decides whether a project is one of the actor's projects. Everything inside a project follows the same rule.
 * Seeing takes being its owner or a member, managing takes being its owner.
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
