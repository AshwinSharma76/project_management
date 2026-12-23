package com.example.project_management_backend.feature.project.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.activity.dto.Change;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import com.example.project_management_backend.feature.activity.service.ActivityService;
import com.example.project_management_backend.feature.leave.service.WorkCalendar;
import com.example.project_management_backend.feature.project.dto.MilestoneProgress;
import com.example.project_management_backend.feature.project.dto.MilestoneRequest;
import com.example.project_management_backend.feature.project.dto.MilestoneResponse;
import com.example.project_management_backend.feature.project.entity.Milestone;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.repository.MilestoneRepository;
import com.example.project_management_backend.feature.project.service.MilestoneService;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Whoever sees the project sees its milestones; the owner and the leads plan them. */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class MilestoneServiceImpl implements MilestoneService {

    private static final SortFields SORT = new SortFields("dueDate", "m.id")
            .optional("dueDate", "m.dueDate").text("name", "m.name").value("createdAt", "m.createdAt");

    private final MilestoneRepository milestoneRepository;
    private final TaskRepository taskRepository;
    private final ProjectAccess projectAccess;
    private final ActivityService activityService;
    private final CurrentActorProvider currentActorProvider;
    private final WorkCalendar calendar;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MilestoneResponse> list(Long projectId, Boolean completed, ListQuery query) {
        Actor actor = viewer();
        projectAccess.findVisible(projectId, actor);
        Page<Milestone> page = milestoneRepository
                .search(projectId, completed, query.pattern(), query.pageable(SORT));
        Map<Long, MilestoneProgress> progress = page.isEmpty() ? Map.of()
                : milestoneRepository.countTasks(page.map(Milestone::getId).getContent()).stream()
                        .collect(Collectors.toMap(MilestoneProgress::milestoneId, Function.identity()));
        return PageResponse.from(page
                .map(m -> MilestoneResponse.from(m, progress.get(m.getId()), calendar.today())));
    }

    @Override
    public MilestoneResponse create(Long projectId, MilestoneRequest request) {
        Actor actor = viewer();
        Project project = projectAccess.findPlannable(projectId, actor, PermissionCode.PROJECT_UPDATE);
        Milestone milestone = milestoneRepository.saveAndFlush(
                new Milestone(project, request.name(), request.description(), request.dueDate()));
        record(actor, milestone, ActivityType.MILESTONE_CREATED,
                List.of(new Change("milestone", null, milestone.getName())));
        log.info("Milestone created: id={}, projectId={}, byUserId={}",
                milestone.getId(), projectId, actor.userId());
        return response(milestone);
    }

    @Override
    public MilestoneResponse update(Long id, MilestoneRequest request) {
        Actor actor = viewer();
        Milestone milestone = findPlannable(id, actor);
        List<Change> changes = new ArrayList<>();
        Change.compare(changes, "milestone", milestone.getName(), request.name());
        Change.compareLongText(changes, "description", milestone.getDescription(), request.description());
        Change.compare(changes, "dueDate", milestone.getDueDate(), request.dueDate());
        milestone.update(request.name(), request.description(), request.dueDate());
        milestoneRepository.saveAndFlush(milestone);
        if (!changes.isEmpty()) {
            record(actor, milestone, ActivityType.MILESTONE_UPDATED, changes);
        }
        log.info("Milestone updated: id={}, byUserId={}", id, actor.userId());
        return response(milestone);
    }

    @Override
    public MilestoneResponse changeCompleted(Long id, boolean completed) {
        Actor actor = viewer();
        Milestone milestone = findPlannable(id, actor);
        if (completed != (milestone.getCompletedAt() != null)) {
            milestone.setCompletedAt(completed ? Instant.now() : null);
            milestoneRepository.saveAndFlush(milestone);
            record(actor, milestone, completed ? ActivityType.MILESTONE_COMPLETED : ActivityType.MILESTONE_REOPENED,
                    List.of(new Change("milestone", null, milestone.getName())));
        }
        log.info("Milestone completed changed: id={}, completed={}, byUserId={}", id, completed, actor.userId());
        return response(milestone);
    }

    @Override
    public void delete(Long id) {
        Actor actor = viewer();
        Milestone milestone = findPlannable(id, actor);
        record(actor, milestone, ActivityType.MILESTONE_DELETED,
                List.of(new Change("milestone", milestone.getName(), null)));
        int tasks = taskRepository.clearMilestone(id);
        milestoneRepository.deleteOne(id);
        log.info("Milestone deleted: id={}, tasks={}, byUserId={}", id, tasks, actor.userId());
    }

    private Actor viewer() {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.PROJECT_VIEW);
        return actor;
    }

    private Milestone findPlannable(Long id, Actor actor) {
        Milestone milestone = milestoneRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Milestone " + id + " was not found"));
        projectAccess.findPlannable(milestone.getProject().getId(), actor, PermissionCode.PROJECT_UPDATE);
        return milestone;
    }

    private void record(Actor actor, Milestone milestone, ActivityType type, List<Change> changes) {
        activityService.record(actor, milestone.getProject(), type, changes);
    }

    private MilestoneResponse response(Milestone milestone) {
        return MilestoneResponse.from(milestone, milestoneRepository.countTasks(List.of(milestone.getId())).stream()
                .findFirst().orElse(null), calendar.today());
    }
}
