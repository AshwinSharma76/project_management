package com.example.project_management_backend.common.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;

class ActorTest {

    private final Actor admin = new Actor(1L, 2, Set.of("ROLE_VIEW"));

    @ParameterizedTest
    @ValueSource(ints = {3, 4, 100})
    void hasAuthorityOverLowerLevels(int level) {
        assertThatCode(() -> admin.requireAuthorityOver(level)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void hasNoAuthorityOverSameOrHigherLevels(int level) {
        assertThatThrownBy(() -> admin.requireAuthorityOver(level)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void requiresPermissionToBeHeld() {
        assertThatCode(() -> admin.requirePermission("ROLE_VIEW")).doesNotThrowAnyException();
        assertThatThrownBy(() -> admin.requirePermission("ROLE_CREATE"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ROLE_CREATE");
    }
}
