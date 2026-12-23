package com.example.project_management_backend.feature.permission.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.feature.permission.dto.PermissionResponse;
import com.example.project_management_backend.feature.permission.service.PermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Permissions", description = "Fixed list of actions the system checks")
@RestController
@RequestMapping("/api/v1/permissions")
@RequiredArgsConstructor
public class PermissionController {

    private final PermissionService permissionService;

    @Operation(summary = "List all permissions, grouped by module")
    @GetMapping
    public ApiResponse<Map<String, List<PermissionResponse>>> list() {
        return ApiResponse.success("Permissions fetched", permissionService.listByModule());
    }
}
