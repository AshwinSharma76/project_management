package com.example.project_management_backend.access;

import com.example.project_management_backend.permission.Permission;
import com.example.project_management_backend.role.Role;
import com.example.project_management_backend.role.RoleRepository;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * TEMPORARY: treats every request as the role named in app.dev.acting-role.
 * Module 3 (Authentication) must replace this with the logged-in user.
 */
@Component
public class DevActorProvider implements CurrentActorProvider {

    private final RoleRepository roleRepository;
    private final String actingRole;

    public DevActorProvider(RoleRepository roleRepository, @Value("${app.dev.acting-role}") String actingRole) {
        this.roleRepository = roleRepository;
        this.actingRole = actingRole;
    }

    @Override
    @Transactional(readOnly = true)
    public Actor current() {
        Role role = roleRepository.findByNameIgnoreCase(actingRole)
                .filter(Role::isActive)
                .orElseThrow(() -> new AccessDeniedException("Your role is not active"));
        return new Actor(role.getLevel(),
                role.getPermissions().stream().map(Permission::getCode).collect(Collectors.toUnmodifiableSet()));
    }
}
