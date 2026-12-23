package com.example.project_management_backend.feature.dashboard.dto;

import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.task.dto.AssigneeCount;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * @param progressPercent share of DONE tasks, rounded down; 0 without tasks
 * @param workload people with at least one task, most open tasks first
 */
public record ProjectSummaryResponse(Long id, String name, ProjectStatus status, LocalDate endDate, boolean archived,
        int progressPercent, TaskStats tasks, List<Workload> workload) {

    /** @param assignee null for tasks nobody is assigned to */
    public record Workload(UserSummary assignee, long total, long open, long overdue) {

        static Workload from(AssigneeCount c) {
            UserSummary user = c.userId() == null ? null : new UserSummary(c.userId(), c.fullName(), c.username());
            return new Workload(user, c.total(), c.open(), c.overdue());
        }
    }

    public static ProjectSummaryResponse from(Project p, TaskStats tasks, List<AssigneeCount> assignees) {
        long done = tasks.byStatus().get(TaskStatus.DONE);
        int progress = tasks.total() == 0 ? 0 : (int) (done * 100 / tasks.total());
        List<Workload> workload = assignees.stream().map(Workload::from)
                .sorted(Comparator.comparingLong(Workload::open).reversed()
                        .thenComparing(w -> w.assignee() == null ? "" : w.assignee().fullName()))
                .toList();
        return new ProjectSummaryResponse(p.getId(), p.getName(), p.getStatus(), p.getEndDate(), p.isArchived(),
                progress, tasks, workload);
    }
}
