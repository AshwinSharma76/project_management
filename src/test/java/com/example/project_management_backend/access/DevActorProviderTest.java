package com.example.project_management_backend.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.project_management_backend.permission.Permission;
import com.example.project_management_backend.role.Role;
import com.example.project_management_backend.role.RoleRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class DevActorProviderTest {

    private final RoleRepository roles = mock(RoleRepository.class);
    private final DevActorProvider provider = new DevActorProvider(roles, "Admin");
    private final Role admin = new Role("Admin", null, 2);

    @Test
    void permissionChangeAppliesOnNextCall() {
        when(roles.findByNameIgnoreCase("Admin")).thenReturn(Optional.of(admin));
        assertThat(provider.current()).isEqualTo(new Actor(2, Set.of()));

        Permission permission = mock(Permission.class);
        when(permission.getCode()).thenReturn("ROLE_VIEW");
        admin.addPermissions(List.of(permission));

        assertThat(provider.current().permissions()).containsExactly("ROLE_VIEW");
    }

    @Test
    void inactiveRoleIsDenied() {
        admin.setActive(false);
        when(roles.findByNameIgnoreCase("Admin")).thenReturn(Optional.of(admin));
        assertThatThrownBy(provider::current).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void unknownRoleIsDenied() {
        when(roles.findByNameIgnoreCase("Admin")).thenReturn(Optional.empty());
        assertThatThrownBy(provider::current).isInstanceOf(AccessDeniedException.class);
    }
}
