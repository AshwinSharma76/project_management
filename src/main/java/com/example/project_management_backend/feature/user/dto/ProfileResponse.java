package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.attendance.entity.Shift;
import com.example.project_management_backend.feature.department.dto.DepartmentSummary;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * @param manager who the user reports to; null without one
 * @param shift working hours that apply to the user; null when there is no default shift either
 * @param team active users who report to this user
 * @param projects without archived ones; empty without PROJECT_VIEW
 */
public record ProfileResponse(Long id, String fullName, String username, String email, RoleSummary role,
        DepartmentSummary department, UserSummary manager, LocalDate joiningDate, WorkingHours shift,
        List<UserSummary> team, List<ProfileProject> projects, Instant createdAt) {

    public record WorkingHours(Long id, String name,
            @Schema(type = "string", example = "09:30:00") LocalTime startTime,
            @Schema(type = "string", example = "18:30:00") LocalTime endTime, int graceMinutes, int breakMinutes) {

        public static WorkingHours from(Shift s) {
            return new WorkingHours(s.getId(), s.getName(), s.getStartTime(), s.getEndTime(), s.getGraceMinutes(),
                    s.getBreakMinutes());
        }
    }

    /** @param openTasks unfinished tasks assigned to the user; null without TASK_VIEW */
    public record ProfileProject(Long id, String name, ProjectStatus status, LocalDate startDate, LocalDate endDate,
            UserSummary owner, ProjectRole myRole, Long openTasks) {
    }
}
