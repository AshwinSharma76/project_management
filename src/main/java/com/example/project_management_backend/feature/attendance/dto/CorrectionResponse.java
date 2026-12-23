package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.entity.AttendanceCorrection;
import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.CorrectionStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * @param oldCheckInAt recorded when the user asked; null without a check-in, like oldCheckOutAt
 * @param decidedBy null while it is pending and for an automatic decision
 */
public record CorrectionResponse(Long id, UserSummary user, LocalDate date, Instant checkInAt, Instant checkOutAt,
        List<WorkBreak> breaks, WorkMode workMode, Instant oldCheckInAt, Instant oldCheckOutAt,
        int oldBreakMinutes, String reason, CorrectionStatus status,
        UserSummary decidedBy, Instant decidedAt, String decisionNote, Instant createdAt) {

    public static CorrectionResponse from(AttendanceCorrection c) {
        return new CorrectionResponse(c.getId(), UserSummary.from(c.getUser()), c.getWorkDate(), c.getCheckInAt(),
                c.getCheckOutAt(), List.copyOf(c.getBreaks()), c.getWorkMode(), c.getOldCheckInAt(),
                c.getOldCheckOutAt(), c.getOldBreakMinutes(), c.getReason(), c.getStatus(),
                UserSummary.from(c.getDecidedBy()), c.getDecidedAt(), c.getDecisionNote(), c.getCreatedAt());
    }
}
