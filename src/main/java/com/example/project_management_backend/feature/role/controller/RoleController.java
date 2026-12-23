package com.example.project_management_backend.feature.role.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.feature.permission.dto.PermissionResponse;
import com.example.project_management_backend.feature.role.dto.AssignPermissionsRequest;
import com.example.project_management_backend.feature.role.dto.RoleRequest;
import com.example.project_management_backend.feature.role.dto.RoleResponse;
import com.example.project_management_backend.feature.role.dto.RoleStatusRequest;
import com.example.project_management_backend.feature.role.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Roles", description = "Dynamic roles and the permissions attached to them")
@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @Operation(summary = "Create a role below your own level. The name must be unique (409).")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<RoleResponse> create(@Valid @RequestBody RoleRequest request) {
        return ApiResponse.success("Role created", roleService.create(request));
    }

    @Operation(summary = "List roles below your own level")
    @GetMapping
    public ApiResponse<List<RoleResponse>> list() {
        return ApiResponse.success("Roles fetched", roleService.list());
    }

    @Operation(summary = "Get one role")
    @GetMapping("/{id}")
    public ApiResponse<RoleResponse> get(@PathVariable("id") Long id) {
        return ApiResponse.success("Role fetched", roleService.get(id));
    }

    @Operation(summary = "Update name, description and level. The name must be unique (409).")
    @PutMapping("/{id}")
    public ApiResponse<RoleResponse> update(@PathVariable("id") Long id, @Valid @RequestBody RoleRequest request) {
        return ApiResponse.success("Role updated", roleService.update(id, request));
    }

    @Operation(summary = "Activate or deactivate a role")
    @PatchMapping("/{id}/status")
    public ApiResponse<RoleResponse> changeStatus(@PathVariable("id") Long id, @Valid @RequestBody RoleStatusRequest request) {
        return ApiResponse.success(
                request.active() ? "Role activated" : "Role deactivated", roleService.changeStatus(id, request.active()));
    }

    @Operation(summary = "List the permissions of a role")
    @GetMapping("/{id}/permissions")
    public ApiResponse<List<PermissionResponse>> permissions(@PathVariable("id") Long id) {
        return ApiResponse.success("Role permissions fetched", roleService.permissions(id));
    }

    @Operation(summary = "Assign permissions to a role. You can only assign permissions you hold.")
    @PostMapping("/{id}/permissions")
    public ApiResponse<List<PermissionResponse>> assignPermissions(
            @PathVariable("id") Long id, @Valid @RequestBody AssignPermissionsRequest request) {
        return ApiResponse.success(
                "Permissions assigned", roleService.assignPermissions(id, request.permissionIds()));
    }

    @Operation(summary = "Revoke one permission from a role")
    @DeleteMapping("/{id}/permissions/{permissionId}")
    public ApiResponse<Void> revokePermission(@PathVariable("id") Long id, @PathVariable("permissionId") Long permissionId) {
        roleService.revokePermission(id, permissionId);
        return ApiResponse.success("Permission revoked", null);
    }
}
