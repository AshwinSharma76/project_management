package com.example.project_management_backend.feature.permission.service;

import com.example.project_management_backend.feature.permission.dto.PermissionResponse;
import java.util.List;
import java.util.Map;

public interface PermissionService {

    /** All permissions, grouped by module. */
    Map<String, List<PermissionResponse>> listByModule();
}
