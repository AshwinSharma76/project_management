package com.example.project_management_backend.feature.role.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.permission.dto.PermissionResponse;
import com.example.project_management_backend.feature.role.dto.AssignPermissionsRequest;
import com.example.project_management_backend.feature.role.dto.RoleRequest;
import com.example.project_management_backend.feature.role.dto.RoleResponse;
import com.example.project_management_backend.feature.role.dto.RoleStatusRequest;
import com.example.project_management_backend.feature.role.dto.SetPermissionsRequest;
import com.example.project_management_backend.feature.role.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
import org.springframework.web.bind.annotation.RequestParam;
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

    @Operation(summary = "List roles below your own level. Search looks in name and description. "
            + "Sort: level, name, createdAt.")
    @GetMapping
    public ApiResponse<PageResponse<RoleResponse>> list(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Roles fetched", roleService.list(active, new ListQuery(search, sort, page, size)));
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

    @Operation(summary = "Activate or deactivate a role. Without users only (409).")
    @PatchMapping("/{id}/status")
    public ApiResponse<RoleResponse> changeStatus(@PathVariable("id") Long id, @Valid @RequestBody RoleStatusRequest request) {
        return ApiResponse.success(
                request.active() ? "Role activated" : "Role deactivated", roleService.changeStatus(id, request.active()));
    }

    @Operation(summary = "Delete a role for good. Without users only (409).")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable("id") Long id) {
        roleService.delete(id);
        return ApiResponse.success("Role deleted", null);
    }

    @Operation(summary = "List the permissions of a role")
    @GetMapping("/{id}/permissions")
    public ApiResponse<List<PermissionResponse>> permissions(@PathVariable("id") Long id) {
        return ApiResponse.success("Role permissions fetched", roleService.permissions(id));
    }

    @Operation(summary = "Replace all permissions of a role. You can only add permissions you hold.")
    @PutMapping("/{id}/permissions")
    public ApiResponse<List<PermissionResponse>> setPermissions(
            @PathVariable("id") Long id, @Valid @RequestBody SetPermissionsRequest request) {
        return ApiResponse.success("Permissions saved", roleService.setPermissions(id, request.permissionIds()));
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
