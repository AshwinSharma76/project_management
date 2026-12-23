package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.leave.enums.HalfDay;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** @param decidedBy null while pending, and for leave that was approved automatically */
public record LeaveResponse(Long id, UserSummary user, LeaveTypeSummary leaveType, LocalDate startDate,
        LocalDate endDate, HalfDay halfDay, BigDecimal days, String reason, LeaveStatus status, UserSummary decidedBy,
        Instant decidedAt, String decisionNote, UserSummary cancelledBy, Instant cancelledAt, Instant createdAt) {

    public static LeaveResponse from(LeaveRequest r) {
        return new LeaveResponse(r.getId(), UserSummary.from(r.getUser()), LeaveTypeSummary.from(r.getLeaveType()),
                r.getStartDate(), r.getEndDate(), r.getHalfDay(), r.getDays(), r.getReason(), r.getStatus(),
                UserSummary.from(r.getDecidedBy()), r.getDecidedAt(), r.getDecisionNote(),
                UserSummary.from(r.getCancelledBy()), r.getCancelledAt(), r.getCreatedAt());
    }
}
