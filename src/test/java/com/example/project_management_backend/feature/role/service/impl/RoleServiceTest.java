package com.example.project_management_backend.feature.role.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.permission.entity.Permission;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.role.dto.RoleRequest;
import com.example.project_management_backend.feature.role.dto.RoleResponse;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

/** Business rules only, with mocked repositories: no database or Spring context needed. */
@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    private static final Set<String> ROLE_PERMISSIONS =
            Set.of("ROLE_VIEW", "ROLE_CREATE", "ROLE_UPDATE", "ROLE_STATUS", "ROLE_PERMISSION_MANAGE");

    @Mock RoleRepository roles;
    @Mock PermissionRepository permissions;
    @Mock UserRepository users;
    @Mock CurrentActorProvider actorProvider;
    @Mock LiveEventPublisher livePublisher;
    @InjectMocks RoleServiceImpl service;

    @BeforeEach
    void actAsAdmin() {
        lenient().when(actorProvider.current()).thenReturn(new Actor(1L, 2, ROLE_PERMISSIONS));
        lenient().when(roles.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    private Role existingRole(int level) {
        Role role = new Role("Existing", "old", level);
        ReflectionTestUtils.setField(role, "id", 10L);
        when(roles.findById(10L)).thenReturn(Optional.of(role));
        return role;
    }

    private static Permission permission(long id, String code) {
        Permission permission = mock(Permission.class);
        lenient().when(permission.getId()).thenReturn(id);
        lenient().when(permission.getCode()).thenReturn(code);
        return permission;
    }

    @Test
    void createSavesActiveRole() {
        RoleResponse created = service.create(new RoleRequest(" Team Lead ", "Leads", 3));

        assertThat(created.name()).isEqualTo("Team Lead");
        assertThat(created.level()).isEqualTo(3);
        assertThat(created.active()).isTrue();
        verify(roles).saveAndFlush(any(Role.class));
    }

    @Test
    void createAtOwnLevelIsDeniedAndNotSaved() {
        assertThatThrownBy(() -> service.create(new RoleRequest("Peer", null, 2)))
                .isInstanceOf(AccessDeniedException.class);
        verify(roles, never()).saveAndFlush(any());
    }

    @Test
    void createWithDuplicateNameIsConflict() {
        when(roles.existsByNameIgnoreCase("Existing")).thenReturn(true);
        assertThatThrownBy(() -> service.create(new RoleRequest("Existing", null, 3)))
                .isInstanceOf(ConflictException.class);
        verify(roles, never()).saveAndFlush(any());
    }

    @Test
    void listAsksOnlyForLevelsBelowActor() {
        when(roles.search(eq(2), eq(true), eq("%man%"), any()))
                .thenReturn(new PageImpl<>(List.of(new Role("Manager", null, 3))));
        assertThat(service.list(true, new ListQuery("Man", null, 0, 20)).items())
                .extracting(RoleResponse::name).containsExactly("Manager");
    }

    @Test
    void getUnknownRoleIsNotFound() {
        when(roles.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void updateChangesFields() {
        existingRole(3);
        RoleResponse updated = service.update(10L, new RoleRequest("New", "new", 4));
        assertThat(updated.name()).isEqualTo("New");
        assertThat(updated.description()).isEqualTo("new");
        assertThat(updated.level()).isEqualTo(4);
    }

    @Test
    void updateCannotRaiseRoleToOwnLevel() {
        Role role = existingRole(3);
        assertThatThrownBy(() -> service.update(10L, new RoleRequest("Existing", null, 2)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(role.getLevel()).isEqualTo(3);
    }

    @Test
    void deactivateKeepsTheRole() {
        Role role = existingRole(3);
        assertThat(service.changeStatus(10L, false).active()).isFalse();
        assertThat(role.isActive()).isFalse();
        verify(roles, never()).delete(any());
    }

    @Test
    void cannotDeactivateRoleThatStillHasUsers() {
        Role role = existingRole(3);
        when(users.existsByRoleId(10L)).thenReturn(true);
        assertThatThrownBy(() -> service.changeStatus(10L, false)).isInstanceOf(ConflictException.class);
        assertThat(role.isActive()).isTrue();
    }

    @Test
    void assignAddsPermissionAndTouchesUpdatedAt() {
        Role role = existingRole(3);
        Permission view = permission(1L, "ROLE_VIEW");
        when(permissions.findAllById(Set.of(1L))).thenReturn(List.of(view));

        service.assignPermissions(10L, Set.of(1L));

        assertThat(role.getPermissions()).containsExactly(view);
        assertThat(role.getUpdatedAt()).isNotNull();
    }

    @Test
    void assignIsAllOrNothingWhenActorLacksOnePermission() {
        Role role = existingRole(3);
        List<Permission> requested = List.of(permission(1L, "ROLE_VIEW"), permission(2L, "USER_CREATE"));
        when(permissions.findAllById(Set.of(1L, 2L))).thenReturn(requested);

        assertThatThrownBy(() -> service.assignPermissions(10L, Set.of(1L, 2L)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(role.getPermissions()).isEmpty();
    }

    @Test
    void revokeRemovesOnlyThatPermission() {
        Role role = existingRole(3);
        Permission view = permission(1L, "ROLE_VIEW");
        Permission create = permission(2L, "ROLE_CREATE");
        role.addPermissions(List.of(view, create));

        service.revokePermission(10L, 1L);

        assertThat(role.getPermissions()).containsExactly(create);
    }

    @Test
    void revokePermissionRoleDoesNotHaveIsNotFound() {
        existingRole(3);
        assertThatThrownBy(() -> service.revokePermission(10L, 1L)).isInstanceOf(NotFoundException.class);
    }
}
