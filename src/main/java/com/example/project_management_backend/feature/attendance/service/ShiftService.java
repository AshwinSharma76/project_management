package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.attendance.dto.ShiftRequest;
import com.example.project_management_backend.feature.attendance.dto.ShiftResponse;

public interface ShiftService {

    PageResponse<ShiftResponse> list(Boolean active, ListQuery query);

    ShiftResponse create(ShiftRequest request);

    /** Days that are already recorded keep the old hours. */
    ShiftResponse update(Long id, ShiftRequest request);

    ShiftResponse changeStatus(Long id, boolean active);

    ShiftResponse makeDefault(Long id);
}
