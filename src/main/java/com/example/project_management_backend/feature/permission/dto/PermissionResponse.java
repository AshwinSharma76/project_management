package com.example.project_management_backend.feature.permission.dto;

import com.example.project_management_backend.feature.permission.entity.Permission;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

public record PermissionResponse(Long id, String code, String module, String description) {

    public static PermissionResponse from(Permission p) {
        return new PermissionResponse(p.getId(), p.getCode(), p.getModule(), p.getDescription());
    }

    public static List<PermissionResponse> from(Collection<Permission> permissions) {
        return permissions.stream()
                .sorted(Comparator.comparing(Permission::getId))
                .map(PermissionResponse::from)
                .toList();
    }
}
