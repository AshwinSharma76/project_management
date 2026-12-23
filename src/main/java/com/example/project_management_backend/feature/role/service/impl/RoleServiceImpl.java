package com.example.project_management_backend.feature.role.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.permission.dto.PermissionResponse;
import com.example.project_management_backend.feature.permission.entity.Permission;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.role.dto.RoleRequest;
import com.example.project_management_backend.feature.role.dto.RoleResponse;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.role.service.RoleService;
import com.example.project_management_backend.feature.user.repository.UserRepository;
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
public class RoleServiceImpl implements RoleService {

    private static final SortFields SORT = new SortFields("level", "r.id").then("r.name")
            .value("level", "r.level").text("name", "r.name").value("createdAt", "r.createdAt");

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    public RoleResponse create(RoleRequest request) {
        Actor actor = actorWith(PermissionCode.ROLE_CREATE);
        actor.requireAuthorityOver(request.level());
        if (roleRepository.existsByNameIgnoreCase(request.name())) {
            throw duplicateName(request.name());
        }
        Role role = new Role(request.name(), request.description(), request.level());
        role = roleRepository.saveAndFlush(role);
        tell(role.getId());
        log.info("Role created: id={}, level={}, byUserId={}", role.getId(), role.getLevel(), actor.userId());
        return RoleResponse.from(role);
    }

    @Transactional(readOnly = true)
    @Override
    public PageResponse<RoleResponse> list(Boolean active, ListQuery query) {
        Actor actor = actorWith(PermissionCode.ROLE_VIEW);
        return PageResponse.from(roleRepository
                .search(actor.level(), active, query.pattern(), query.pageable(SORT))
                .map(RoleResponse::from));
    }

    @Transactional(readOnly = true)
    @Override
    public RoleResponse get(Long id) {
        return RoleResponse.from(findManageable(id, actorWith(PermissionCode.ROLE_VIEW)));
    }

    @Override
    public RoleResponse update(Long id, RoleRequest request) {
        Actor actor = actorWith(PermissionCode.ROLE_UPDATE);
        Role role = findAndLock(id, actor);
        actor.requireAuthorityOver(request.level());
        if (roleRepository.existsByNameIgnoreCaseAndIdNot(request.name(), id)) {
            throw duplicateName(request.name());
        }
        int oldLevel = role.getLevel();
        role.update(request.name(), request.description(), request.level());
        roleRepository.saveAndFlush(role);
        tell(id);
        log.info("Role updated: id={}, level={}->{}, byUserId={}", id, oldLevel, role.getLevel(), actor.userId());
        return RoleResponse.from(role);
    }

    @Override
    public RoleResponse changeStatus(Long id, boolean active) {
        Actor actor = actorWith(PermissionCode.ROLE_STATUS);
        Role role = findAndLock(id, actor);
        if (!active && userRepository.existsByRoleId(id)) {
            throw new ConflictException("Move the users of this role to another role before deactivating it");
        }
        role.setActive(active);
        roleRepository.saveAndFlush(role);
        tell(id);
        log.info("Role status changed: id={}, active={}, byUserId={}", id, active, actor.userId());
        return RoleResponse.from(role);
    }

    @Transactional(readOnly = true)
    @Override
    public List<PermissionResponse> permissions(Long id) {
        Role role = findManageable(id, actorWith(PermissionCode.ROLE_VIEW));
        return PermissionResponse.from(role.getPermissions());
    }

    @Override
    public List<PermissionResponse> assignPermissions(Long id, Set<Long> permissionIds) {
        Actor actor = actorWith(PermissionCode.ROLE_PERMISSION_MANAGE);
        Role role = findAndLock(id, actor);
        List<Permission> permissions = findPermissions(permissionIds);
        // Nobody can hand out a permission they do not hold themselves.
        permissions.forEach(p -> actor.requirePermission(p.getCode()));
        role.addPermissions(permissions);
        roleRepository.flush();
        tell(id);
        log.info("Permissions assigned: roleId={}, permissionIds={}, byUserId={}", id, permissionIds, actor.userId());
        return PermissionResponse.from(role.getPermissions());
    }

    @Override
    public List<PermissionResponse> setPermissions(Long id, Set<Long> permissionIds) {
        Actor actor = actorWith(PermissionCode.ROLE_PERMISSION_MANAGE);
        Role role = findAndLock(id, actor);
        List<Permission> permissions = findPermissions(permissionIds);
        permissions.stream().filter(p -> !role.getPermissions().contains(p))
                .forEach(p -> actor.requirePermission(p.getCode()));
        role.setPermissions(permissions);
        roleRepository.flush();
        tell(id);
        log.info("Permissions set: roleId={}, permissionIds={}, byUserId={}", id, permissionIds, actor.userId());
        return PermissionResponse.from(role.getPermissions());
    }

    @Override
    public void delete(Long id) {
        Actor actor = actorWith(PermissionCode.ROLE_DELETE);
        Role role = findAndLock(id, actor);
        if (userRepository.existsByRoleId(id)) {
            throw new ConflictException("Move the users of this role to another role before deleting it");
        }
        roleRepository.delete(role);
        roleRepository.flush();
        tell(id);
        log.info("Role deleted: id={}, byUserId={}", id, actor.userId());
    }

    @Override
    public void revokePermission(Long id, Long permissionId) {
        Actor actor = actorWith(PermissionCode.ROLE_PERMISSION_MANAGE);
        Role role = findAndLock(id, actor);
        if (!role.removePermission(permissionId)) {
            throw new NotFoundException("Role " + id + " does not have permission " + permissionId);
        }
        roleRepository.flush();
        tell(id);
        log.info("Permission revoked: roleId={}, permissionId={}, byUserId={}", id, permissionId, actor.userId());
    }

    private List<Permission> findPermissions(Set<Long> ids) {
        List<Permission> permissions = permissionRepository.findAllById(ids);
        if (permissions.size() != ids.size()) {
            throw new NotFoundException("One or more permissions were not found");
        }
        return permissions;
    }

    /** Everybody: the permissions of the own role may have changed. */
    private void tell(Long id) {
        livePublisher.publish(LiveEvent.of(LiveResource.ROLE, id).toEveryone());
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    /** For changes: a parallel change of the same role has to wait. */
    private Role findAndLock(Long id, Actor actor) {
        roleRepository.lock(id);
        return findManageable(id, actor);
    }

    /** The role of the administrator is treated as if it did not exist, also for the administrator. */
    private Role findManageable(Long id, Actor actor) {
        Role role = roleRepository.findById(id).filter(r -> !r.isAdministrator())
                .orElseThrow(() -> new NotFoundException("Role " + id + " was not found"));
        actor.requireAuthorityOver(role.getLevel());
        return role;
    }

    private static ConflictException duplicateName(String name) {
        return new ConflictException("Role name '" + name + "' already exists");
    }
}
