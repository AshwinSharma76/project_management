package com.example.project_management_backend.feature.leave.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.leave.dto.AbsenceResponse;
import com.example.project_management_backend.feature.leave.dto.ApplyLeaveRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveDatesRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveDetailsResponse;
import com.example.project_management_backend.feature.leave.dto.LeavePreviewResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveResponse;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import java.time.LocalDate;
import java.util.List;

public interface LeaveService {

    /** Runs all checks of {@link #apply} without saving anything. */
    LeavePreviewResponse preview(LeaveDatesRequest request);

    LeaveResponse apply(ApplyLeaveRequest request);

    PageResponse<LeaveResponse> mine(LeaveStatus status, Long leaveTypeId, ListQuery query);

    /** For the user and for everybody who may decide on it. */
    LeaveDetailsResponse get(Long id);

    /** The user: until the leave starts. A policy manager: at any time, for example after an early return. */
    LeaveResponse cancel(Long id);

    PageResponse<LeaveResponse> team(LeaveStatus status, Long userId, Long departmentId, Long leaveTypeId,
            LocalDate from, LocalDate to, ListQuery query);

    LeaveResponse approve(Long id, String note);

    LeaveResponse reject(Long id, String note);

    /** Approved leave of the own department and team. Without dates: the current month. */
    List<AbsenceResponse> calendar(LocalDate from, LocalDate to);
}
