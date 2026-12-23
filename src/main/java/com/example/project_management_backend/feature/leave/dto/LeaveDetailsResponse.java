package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.task.entity.Task;
import java.time.LocalDate;
import java.util.List;

/**
 * @param canDecide whether you may approve or reject it now
 * @param colleaguesAway others of the department or team who are away at the same time; empty for your own leave
 * @param tasksDue open tasks of the user that are due during the leave, if you can open their project; empty for
 *                 your own leave
 */
public record LeaveDetailsResponse(LeaveResponse leave, boolean canDecide, List<AbsenceResponse> colleaguesAway,
        List<TaskDue> tasksDue) {

    public record TaskDue(Long id, String title, LocalDate dueDate, String project) {

        public static TaskDue from(Task task) {
            return new TaskDue(task.getId(), task.getTitle(), task.getDueDate(), task.getProject().getName());
        }
    }
}
