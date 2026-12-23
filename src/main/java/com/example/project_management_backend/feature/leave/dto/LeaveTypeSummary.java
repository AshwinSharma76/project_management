package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.leave.entity.LeaveType;

/** The few fields shown inside other objects. */
public record LeaveTypeSummary(Long id, String name, boolean paid) {

    public static LeaveTypeSummary from(LeaveType type) {
        return new LeaveTypeSummary(type.getId(), type.getName(), type.isPaid());
    }
}
