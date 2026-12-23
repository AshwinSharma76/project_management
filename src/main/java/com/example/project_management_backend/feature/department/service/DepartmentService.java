package com.example.project_management_backend.feature.department.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.department.dto.DepartmentRequest;
import com.example.project_management_backend.feature.department.dto.DepartmentResponse;

public interface DepartmentService {

    DepartmentResponse create(DepartmentRequest request);

    /** For dropdowns; needs no permission. */
    PageResponse<DepartmentResponse> list(Boolean active, ListQuery query);

    DepartmentResponse rename(Long id, DepartmentRequest request);

    DepartmentResponse changeStatus(Long id, boolean active);
}
