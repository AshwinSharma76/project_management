package com.example.project_management_backend.permission;

import com.example.project_management_backend.access.CurrentActorProvider;
import com.example.project_management_backend.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Permissions", description = "Fixed list of actions the system checks")
@RestController
@RequestMapping("/api/v1/permissions")
@RequiredArgsConstructor
public class PermissionController {

    private final PermissionRepository permissionRepository;
    private final CurrentActorProvider currentActorProvider;

    @Operation(summary = "List all permissions, grouped by module")
    @GetMapping
    public ApiResponse<Map<String, List<PermissionResponse>>> list() {
        currentActorProvider.current().requirePermission(PermissionCode.ROLE_VIEW);
        Map<String, List<PermissionResponse>> byModule = permissionRepository.findAllByOrderByIdAsc().stream()
                .map(PermissionResponse::from)
                .collect(Collectors.groupingBy(
                        PermissionResponse::module, LinkedHashMap::new, Collectors.toList()));
        return ApiResponse.success("Permissions fetched", byModule);
    }
}
