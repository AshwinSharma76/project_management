package com.example.project_management_backend.feature.dashboard.dto;

/**
 * What waits for a decision of the user.
 *
 * @param leave leave requests; null without LEAVE_APPROVE
 * @param corrections attendance corrections; null without ATTENDANCE_APPROVE
 */
public record PendingApprovals(long total, Long leave, Long corrections) {

    /** @return null for somebody who decides on nothing */
    public static PendingApprovals of(Long leave, Long corrections) {
        return leave == null && corrections == null ? null
                : new PendingApprovals((leave == null ? 0 : leave) + (corrections == null ? 0 : corrections),
                        leave, corrections);
    }
}
