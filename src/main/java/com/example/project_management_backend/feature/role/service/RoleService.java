package com.example.project_management_backend.feature.role.service;

import com.example.project_management_backend.feature.permission.dto.PermissionResponse;
import com.example.project_management_backend.feature.role.dto.RoleRequest;
import com.example.project_management_backend.feature.role.dto.RoleResponse;
import java.util.List;
import java.util.Set;

public interface RoleService {

    RoleResponse create(RoleRequest request);

    List<RoleResponse> list();

    RoleResponse get(Long id);

    RoleResponse update(Long id, RoleRequest request);

    RoleResponse changeStatus(Long id, boolean active);

    List<PermissionResponse> permissions(Long id);

    List<PermissionResponse> assignPermissions(Long id, Set<Long> permissionIds);

    void revokePermission(Long id, Long permissionId);
}
