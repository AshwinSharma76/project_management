package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.attendance.dto.ShiftSummary;
import com.example.project_management_backend.feature.department.dto.DepartmentSummary;
import com.example.project_management_backend.feature.user.entity.User;
import java.time.Instant;
import java.time.LocalDate;

/** @param shift null when the default shift applies */
public record UserResponse(Long id, String fullName, String username, String email, RoleSummary role,
        DepartmentSummary department, UserSummary manager, LocalDate joiningDate, ShiftSummary shift, boolean active,
        Instant createdAt, Instant updatedAt) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getFullName(), u.getUsername(), u.getEmail(),
                RoleSummary.from(u.getRole()), DepartmentSummary.from(u.getDepartment()), 
                UserSummary.from(u.getManager()), u.getJoiningDate(), ShiftSummary.from(u.getShift()), u.isActive(), u.getCreatedAt(), u.getUpdatedAt());
    }
}
