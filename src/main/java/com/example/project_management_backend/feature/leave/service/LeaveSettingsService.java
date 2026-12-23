package com.example.project_management_backend.feature.leave.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.leave.dto.HolidayRequest;
import com.example.project_management_backend.feature.leave.dto.HolidayResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveLimitResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveLimitsRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveTypeRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveTypeResponse;
import java.util.List;

/** Everybody may read leave types and holidays; changing them needs LEAVE_POLICY_MANAGE. */
public interface LeaveSettingsService {

    PageResponse<LeaveTypeResponse> types(Boolean active, ListQuery query);

    LeaveTypeResponse createType(LeaveTypeRequest request);

    LeaveTypeResponse updateType(Long id, LeaveTypeRequest request);

    /** One entry per active leave type. */
    List<LeaveLimitResponse> limits(Long departmentId);

    List<LeaveLimitResponse> replaceLimits(Long departmentId, LeaveLimitsRequest request);

    /** @param year calendar year; null for the current one */
    PageResponse<HolidayResponse> holidays(Integer year, ListQuery query);

    /** Gives the day back to everybody who has leave on it. */
    HolidayResponse addHoliday(HolidayRequest request);

    void deleteHoliday(Long id);
}
