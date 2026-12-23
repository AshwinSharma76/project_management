package com.example.project_management_backend.role;

import com.example.project_management_backend.access.Actor;
import com.example.project_management_backend.access.CurrentActorProvider;
import com.example.project_management_backend.common.ConflictException;
import com.example.project_management_backend.common.NotFoundException;
import com.example.project_management_backend.permission.Permission;
import com.example.project_management_backend.permission.PermissionCode;
import com.example.project_management_backend.permission.PermissionRepository;
import com.example.project_management_backend.permission.PermissionResponse;
import com.example.project_management_backend.user.UserRepository;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class RoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final CurrentActorProvider currentActorProvider;

    public RoleResponse create(RoleRequest request) {
        Actor actor = actorWith(PermissionCode.ROLE_CREATE);
        actor.requireAuthorityOver(request.level());
        if (roleRepository.existsByNameIgnoreCase(request.name())) {
            throw duplicateName(request.name());
        }
        Role role = new Role(request.name(), request.description(), request.level());
        role = roleRepository.saveAndFlush(role);
        log.info("Role created: id={}, level={}, byUserId={}", role.getId(), role.getLevel(), actor.userId());
        return RoleResponse.from(role);
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> list() {
        Actor actor = actorWith(PermissionCode.ROLE_VIEW);
        return roleRepository.findByLevelGreaterThanOrderByLevelAscNameAsc(actor.level()).stream()
                .map(RoleResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public RoleResponse get(Long id) {
        return RoleResponse.from(findManageable(id, actorWith(PermissionCode.ROLE_VIEW)));
    }

    public RoleResponse update(Long id, RoleRequest request) {
        Actor actor = actorWith(PermissionCode.ROLE_UPDATE);
        Role role = findManageable(id, actor);
        actor.requireAuthorityOver(request.level());
        if (roleRepository.existsByNameIgnoreCaseAndIdNot(request.name(), id)) {
            throw duplicateName(request.name());
        }
        int oldLevel = role.getLevel();
        role.update(request.name(), request.description(), request.level());
        roleRepository.saveAndFlush(role);
        log.info("Role updated: id={}, level={}->{}, byUserId={}", id, oldLevel, role.getLevel(), actor.userId());
        return RoleResponse.from(role);
    }

    public RoleResponse changeStatus(Long id, boolean active) {
        Actor actor = actorWith(PermissionCode.ROLE_STATUS);
        Role role = findManageable(id, actor);
        if (!active && userRepository.existsByRoleId(id)) {
            throw new ConflictException("Move the users of this role to another role before deactivating it");
        }
        role.setActive(active);
        roleRepository.saveAndFlush(role);
        log.info("Role status changed: id={}, active={}, byUserId={}", id, active, actor.userId());
        return RoleResponse.from(role);
    }

    @Transactional(readOnly = true)
    public List<PermissionResponse> permissions(Long id) {
        Role role = findManageable(id, actorWith(PermissionCode.ROLE_VIEW));
        return PermissionResponse.from(role.getPermissions());
    }

    public List<PermissionResponse> assignPermissions(Long id, Set<Long> permissionIds) {
        Actor actor = actorWith(PermissionCode.ROLE_PERMISSION_MANAGE);
        Role role = findManageable(id, actor);
        List<Permission> permissions = permissionRepository.findAllById(permissionIds);
        if (permissions.size() != permissionIds.size()) {
            throw new NotFoundException("One or more permissions were not found");
        }
        // Nobody can hand out a permission they do not hold themselves.
        permissions.forEach(p -> actor.requirePermission(p.getCode()));
        role.addPermissions(permissions);
        roleRepository.flush();
        log.info("Permissions assigned: roleId={}, permissionIds={}, byUserId={}", id, permissionIds, actor.userId());
        return PermissionResponse.from(role.getPermissions());
    }

    public void revokePermission(Long id, Long permissionId) {
        Actor actor = actorWith(PermissionCode.ROLE_PERMISSION_MANAGE);
        Role role = findManageable(id, actor);
        if (!role.removePermission(permissionId)) {
            throw new NotFoundException("Role " + id + " does not have permission " + permissionId);
        }
        roleRepository.flush();
        log.info("Permission revoked: roleId={}, permissionId={}, byUserId={}", id, permissionId, actor.userId());
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    private Role findManageable(Long id, Actor actor) {
        Role role = roleRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Role " + id + " was not found"));
        actor.requireAuthorityOver(role.getLevel());
        return role;
    }

    private static ConflictException duplicateName(String name) {
        return new ConflictException("Role name '" + name + "' already exists");
    }
}
