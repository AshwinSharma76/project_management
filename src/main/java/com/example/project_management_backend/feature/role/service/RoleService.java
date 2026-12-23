package com.example.project_management_backend.feature.role.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.permission.dto.PermissionResponse;
import com.example.project_management_backend.feature.role.dto.RoleRequest;
import com.example.project_management_backend.feature.role.dto.RoleResponse;
import java.util.List;
import java.util.Set;

public interface RoleService {

    RoleResponse create(RoleRequest request);

    PageResponse<RoleResponse> list(Boolean active, ListQuery query);

    RoleResponse get(Long id);

    RoleResponse update(Long id, RoleRequest request);

    RoleResponse changeStatus(Long id, boolean active);

    List<PermissionResponse> permissions(Long id);

    List<PermissionResponse> assignPermissions(Long id, Set<Long> permissionIds);

    /** Replaces all permissions of the role. */
    List<PermissionResponse> setPermissions(Long id, Set<Long> permissionIds);

    /** Only without users. */
    void delete(Long id);

    void revokePermission(Long id, Long permissionId);
}
