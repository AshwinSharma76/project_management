package com.example.project_management_backend.feature.project.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.project.dto.MilestoneRequest;
import com.example.project_management_backend.feature.project.dto.MilestoneResponse;

public interface MilestoneService {

    PageResponse<MilestoneResponse> list(Long projectId, Boolean completed, ListQuery query);

    MilestoneResponse create(Long projectId, MilestoneRequest request);

    MilestoneResponse update(Long id, MilestoneRequest request);

    MilestoneResponse changeCompleted(Long id, boolean completed);

    /** Its tasks stay in the project. */
    void delete(Long id);
}
