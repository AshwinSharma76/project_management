package com.example.project_management_backend.feature.permission.service.impl;

import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.permission.dto.PermissionResponse;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.permission.service.PermissionService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PermissionServiceImpl implements PermissionService {

    private final PermissionRepository permissionRepository;
    private final CurrentActorProvider currentActorProvider;

    @Override
    public Map<String, List<PermissionResponse>> listByModule() {
        currentActorProvider.current().requirePermission(PermissionCode.ROLE_VIEW);
        return permissionRepository.findAllByOrderByIdAsc().stream()
                .map(PermissionResponse::from)
                .collect(Collectors.groupingBy(
                        PermissionResponse::module, LinkedHashMap::new, Collectors.toList()));
    }
}
