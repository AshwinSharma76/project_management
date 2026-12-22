package com.example.project_management_backend.access;

import java.util.Set;
import org.springframework.security.access.AccessDeniedException;

/** Who is making the request: their authority level (lower number = higher authority) and permissions. */
public record Actor(int level, Set<String> permissions) {

    public void requirePermission(String code) {
        if (!permissions.contains(code)) {
            throw new AccessDeniedException("Missing permission: " + code);
        }
    }

    /** Hierarchy rule: an actor may only touch levels strictly below their own. */
    public void requireAuthorityOver(int targetLevel) {
        if (targetLevel <= level) {
            throw new AccessDeniedException("Only roles below your own authority level (" + level + ") are allowed");
        }
    }
}
