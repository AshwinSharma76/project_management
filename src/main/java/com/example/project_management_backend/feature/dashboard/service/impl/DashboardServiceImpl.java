package com.example.project_management_backend.feature.dashboard.service.impl;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.dashboard.dto.DashboardResponse;
import com.example.project_management_backend.feature.dashboard.dto.ProjectStats;
import com.example.project_management_backend.feature.dashboard.dto.ProjectSummaryResponse;
import com.example.project_management_backend.feature.dashboard.dto.TaskStats;
import com.example.project_management_backend.feature.dashboard.service.DashboardService;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Counts exactly what the lists show to the same user. */
@Service
@Transactional(readOnly = true)
public class DashboardServiceImpl implements DashboardService {

    private static final int DUE_SOON_DAYS = 7;

    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final ProjectAccess projectAccess;
    private final CurrentActorProvider currentActorProvider;
    private final ZoneId zone;

    public DashboardServiceImpl(ProjectRepository projectRepository, TaskRepository taskRepository,
            ProjectAccess projectAccess, CurrentActorProvider currentActorProvider,
            @Value("${app.time-zone}") ZoneId zone) {
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.projectAccess = projectAccess;
        this.currentActorProvider = currentActorProvider;
        this.zone = zone;
    }

    /** The first screen after login, so a missing permission empties a section instead of failing the call. */
    @Override
    public DashboardResponse overview() {
        Actor actor = currentActorProvider.current();
        boolean viewAll = ProjectAccess.canAccessAll(actor);
        ProjectStats projects = null;
        if (actor.permissions().contains(PermissionCode.PROJECT_VIEW)) {
            projects = ProjectStats.from(projectRepository.countByStatus(viewAll, actor.userId()));
        }
        if (!actor.permissions().contains(PermissionCode.TASK_VIEW)) {
            return new DashboardResponse(projects, null, null);
        }
        LocalDate today = LocalDate.now(zone);
        LocalDate soon = today.plusDays(DUE_SOON_DAYS);
        return new DashboardResponse(projects,
                TaskStats.from(taskRepository.countVisible(viewAll, actor.userId(), null, today, soon)),
                TaskStats.from(taskRepository.countVisible(viewAll, actor.userId(), actor.userId(), today, soon)));
    }

    @Override
    public ProjectSummaryResponse projectSummary(Long projectId) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.TASK_VIEW);
        Project project = projectAccess.findVisible(projectId, actor);
        LocalDate today = LocalDate.now(zone);
        TaskStats tasks = TaskStats.from(
                taskRepository.countInProject(projectId, today, today.plusDays(DUE_SOON_DAYS)));
        return ProjectSummaryResponse.from(project, tasks, taskRepository.countByAssignee(projectId, today));
    }
}
