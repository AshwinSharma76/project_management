package com.example.project_management_backend.feature.dashboard.dto;

import com.example.project_management_backend.feature.task.dto.TaskStatusCount;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * @param open everything that is not DONE
 * @param overdue open and due before today
 * @param dueSoon open and due today or in the next 7 days
 * @param byStatus every status, 0 included
 */
public record TaskStats(long total, long open, long overdue, long dueSoon, Map<TaskStatus, Long> byStatus) {

    public static TaskStats from(List<TaskStatusCount> counts) {
        Map<TaskStatus, Long> byStatus = new EnumMap<>(TaskStatus.class);
        for (TaskStatus status : TaskStatus.values()) {
            byStatus.put(status, 0L);
        }
        counts.forEach(c -> byStatus.put(c.status(), c.total()));
        long total = counts.stream().mapToLong(TaskStatusCount::total).sum();
        return new TaskStats(total, total - byStatus.get(TaskStatus.DONE),
                counts.stream().mapToLong(TaskStatusCount::overdue).sum(),
                counts.stream().mapToLong(TaskStatusCount::dueSoon).sum(), byStatus);
    }
}
