package com.example.project_management_backend.feature.leave.dto;

import java.math.BigDecimal;

/**
 * @param entitled days for this year from the department limit, less for somebody who joined during the year;
 *                 null means unlimited
 * @param adjusted days added or taken away by an administrator
 * @param used approved days
 * @param pending days waiting for a decision; they are reserved
 * @param remaining what can still be applied for; null means unlimited
 */
public record LeaveBalanceResponse(LeaveTypeSummary leaveType, int year, boolean allowed, BigDecimal entitled,
        BigDecimal adjusted, BigDecimal used, BigDecimal pending, BigDecimal remaining) {
}
