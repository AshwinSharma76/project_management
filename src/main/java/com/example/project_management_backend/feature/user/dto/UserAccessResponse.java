package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.feature.permission.entity.Permission;
import com.example.project_management_backend.feature.user.entity.User;
import java.util.List;
import java.util.Set;

public record UserAccessResponse(Long userId, RoleSummary role, List<Item> permissions) {

    /**
     * @param fromRole the role has it
     * @param custom true when given to this user, false when taken from this user, null when it follows the role
     * @param allowed what counts in the end
     */
    public record Item(Long id, String code, String module, String description, boolean fromRole, Boolean custom,
            boolean allowed) {
    }

    /** @param all every permission there is */
    public static UserAccessResponse from(User user, List<Permission> all) {
        Set<String> allowed = Actor.from(user).permissions();
        return new UserAccessResponse(user.getId(), RoleSummary.from(user.getRole()), all.stream()
                .map(p -> new Item(p.getId(), p.getCode(), p.getModule(), p.getDescription(),
                        user.getRole().getPermissions().contains(p), user.getAccess().get(p.getCode()),
                        allowed.contains(p.getCode()))).toList());
    }
}
