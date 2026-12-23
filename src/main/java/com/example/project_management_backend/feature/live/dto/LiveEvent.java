package com.example.project_management_backend.feature.live.dto;

import com.example.project_management_backend.feature.department.entity.Department;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A change and who may hear of it. It is enough to match one of the audiences.
 *
 * @param projectId everybody who can open this project
 * @param userIds these users
 * @param departmentId everybody in this department
 * @param permission everybody with this permission who is above the level
 */
public record LiveEvent(LiveResource resource, Long id, boolean everyone, Long projectId, Set<Long> userIds,
        Long departmentId, String permission, int level) {

    /** Starts without any audience. */
    public static LiveEvent of(LiveResource resource, Long id) {
        return new LiveEvent(resource, id, false, null, Set.of(), null, null, 0);
    }

    public LiveEvent toEveryone() {
        return new LiveEvent(resource, id, true, projectId, userIds, departmentId, permission, level);
    }

    public LiveEvent toProject(Long projectId) {
        return new LiveEvent(resource, id, everyone, projectId, userIds, departmentId, permission, level);
    }

    /** @param users null entries are left out */
    public LiveEvent toUsers(Long... users) {
        return new LiveEvent(resource, id, everyone, projectId,
                Stream.of(users).filter(Objects::nonNull).collect(Collectors.toSet()), departmentId, permission,
                level);
    }

    /** @param department may be null */
    public LiveEvent toDepartment(Department department) {
        return new LiveEvent(resource, id, everyone, projectId, userIds,
                department == null ? null : department.getId(), permission, level);
    }

    public LiveEvent toPermissionAbove(String permission, int level) {
        return new LiveEvent(resource, id, everyone, projectId, userIds, departmentId, permission, level);
    }

    public LiveChange change() {
        return new LiveChange(resource, id, projectId);
    }
}
