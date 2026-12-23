package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.leave.entity.LeaveLimit;
import com.example.project_management_backend.feature.leave.entity.LeaveType;
import java.math.BigDecimal;

/**
 * @param daysPerYear null means unlimited, or not allowed
 * @param isDefault true when the department has no limit of its own for this type
 */
public record LeaveLimitResponse(LeaveTypeSummary leaveType, boolean allowed, BigDecimal daysPerYear,
        boolean isDefault) {

    /** @param limit null when the department has none for this type */
    public static LeaveLimitResponse from(LeaveType type, LeaveLimit limit) {
        return limit == null
                ? new LeaveLimitResponse(LeaveTypeSummary.from(type), true, type.getDaysPerYear(), true)
                : new LeaveLimitResponse(LeaveTypeSummary.from(type), limit.isAllowed(), limit.getDaysPerYear(), false);
    }
}
