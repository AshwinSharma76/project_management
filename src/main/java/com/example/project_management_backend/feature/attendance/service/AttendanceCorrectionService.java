package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.attendance.dto.CorrectionRequest;
import com.example.project_management_backend.feature.attendance.dto.CorrectionResponse;
import com.example.project_management_backend.feature.attendance.enums.CorrectionStatus;

public interface AttendanceCorrectionService {

    CorrectionResponse request(CorrectionRequest request);

    PageResponse<CorrectionResponse> mine(CorrectionStatus status, ListQuery query);

    PageResponse<CorrectionResponse> team(CorrectionStatus status, Long userId, ListQuery query);

    /** Writes the times into the attendance. */
    CorrectionResponse approve(Long id, String note);

    CorrectionResponse reject(Long id, String note);

    /** Own corrections that are still pending. */
    CorrectionResponse cancel(Long id);
}
