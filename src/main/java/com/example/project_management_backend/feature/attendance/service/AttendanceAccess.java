package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Who decides on the corrections of a user: their reporting manager, and everybody above them who manages attendance.
 * Nobody decides on their own, because nobody is above themselves.
 */
@Component
@RequiredArgsConstructor
public class AttendanceAccess {

    private final UserRepository userRepository;

    public static boolean decidesOnAll(Actor actor) {
        return actor.permissions().contains(PermissionCode.ATTENDANCE_MANAGE);
    }

    public boolean mayDecide(Actor actor, User user) {
        return actor.permissions().contains(PermissionCode.ATTENDANCE_APPROVE)
                && actor.level() < user.getRole().getLevel()
                && (decidesOnAll(actor)
                        || user.getManager() != null && user.getManager().getId().equals(actor.userId()));
    }

    /** Who is told about a new correction: the manager, or the administrators when no manager can decide. */
    public List<User> approversOf(User user) {
        User manager = user.getManager();
        if (manager != null && manager.canSignIn() && mayDecide(Actor.from(manager), user)) {
            return List.of(manager);
        }
        return userRepository.findAboveWithPermissions(user.getRole().getLevel(),
                PermissionCode.ATTENDANCE_APPROVE, PermissionCode.ATTENDANCE_MANAGE);
    }

    /** The highest user has nobody above who could decide. */
    public boolean isHighest(User user) {
        return !userRepository.existsActiveAbove(user.getRole().getLevel());
    }
}
