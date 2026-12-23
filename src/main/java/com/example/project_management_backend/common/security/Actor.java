package com.example.project_management_backend.common.security;

import com.example.project_management_backend.feature.permission.entity.Permission;
import com.example.project_management_backend.feature.user.entity.User;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;

/** Who is making the request: their authority level (lower number = higher authority) and permissions. */
public record Actor(Long userId, int level, Set<String> permissions) {

    public static Actor from(User user) {
        return new Actor(user.getId(), user.getRole().getLevel(), permissionsOf(user));
    }

    /**
     * The administrator has every permission, always. Everybody else has those of the role, changed by what was given
     * to or taken from this user.
     */
    private static Set<String> permissionsOf(User user) {
        if (user.getRole().isAdministrator()) {
            return PermissionCode.ALL;
        }
        Set<String> codes = user.getRole().getPermissions().stream().map(Permission::getCode)
                .collect(Collectors.toSet());
        user.getAccess().forEach((code, given) -> {
            if (given) {
                codes.add(code);
            } else {
                codes.remove(code);
            }
        });
        return Set.copyOf(codes);
    }

    public void requirePermission(String code) {
        if (!permissions.contains(code)) {
            throw new AccessDeniedException("Missing permission: " + code);
        }
    }

    /** Hierarchy rule: an actor may only touch levels strictly below their own. */
    public void requireAuthorityOver(int targetLevel) {
        if (targetLevel <= level) {
            throw new AccessDeniedException("Only users and roles below your own authority level (" + level + ") are allowed");
        }
    }
}
