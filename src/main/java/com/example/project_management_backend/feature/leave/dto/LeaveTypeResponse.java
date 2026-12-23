package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.leave.entity.LeaveType;
import java.math.BigDecimal;
import java.time.Instant;

public record LeaveTypeResponse(Long id, String name, boolean paid, BigDecimal daysPerYear, int backdateDays,
        boolean active, Instant createdAt, Instant updatedAt) {

    public static LeaveTypeResponse from(LeaveType t) {
        return new LeaveTypeResponse(t.getId(), t.getName(), t.isPaid(), t.getDaysPerYear(), t.getBackdateDays(),
                t.isActive(), t.getCreatedAt(), t.getUpdatedAt());
    }
}
