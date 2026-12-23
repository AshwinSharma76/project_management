package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.leave.enums.HalfDay;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.LocalDate;

/** Who is away and when. Leaves out type and reason, because colleagues see it too. */
public record AbsenceResponse(UserSummary user, LocalDate startDate, LocalDate endDate, HalfDay halfDay,
        LeaveStatus status) {

    public static AbsenceResponse from(LeaveRequest r) {
        return new AbsenceResponse(UserSummary.from(r.getUser()), r.getStartDate(), r.getEndDate(), r.getHalfDay(),
                r.getStatus());
    }
}
