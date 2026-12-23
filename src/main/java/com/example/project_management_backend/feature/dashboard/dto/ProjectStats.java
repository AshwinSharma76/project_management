package com.example.project_management_backend.feature.dashboard.dto;

import com.example.project_management_backend.feature.project.dto.ProjectStatusCount;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** @param byStatus every status, 0 included */
public record ProjectStats(long total, Map<ProjectStatus, Long> byStatus) {

    public static ProjectStats from(List<ProjectStatusCount> counts) {
        Map<ProjectStatus, Long> byStatus = new EnumMap<>(ProjectStatus.class);
        for (ProjectStatus status : ProjectStatus.values()) {
            byStatus.put(status, 0L);
        }
        counts.forEach(c -> byStatus.put(c.status(), c.total()));
        return new ProjectStats(counts.stream().mapToLong(ProjectStatusCount::total).sum(), byStatus);
    }
}
