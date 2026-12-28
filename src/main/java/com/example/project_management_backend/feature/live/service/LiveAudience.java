package com.example.project_management_backend.feature.live.service;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.live.dto.LiveChange;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Decides who hears of a change, with the roles and teams as they are now. */
@Component
@RequiredArgsConstructor
public class LiveAudience {

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;

    /**
     * @return the changes for each of these users, possibly none. Users who may no longer sign in are left out.
     */
    @Transactional(readOnly = true)
    public Map<Long, Set<LiveChange>> find(Set<Long> userIds, List<LiveEvent> events) {
        Map<Long, Set<Long>> participants = new HashMap<>();
        for (LiveEvent event : events) {
            if (event.projectId() != null) {
                participants.computeIfAbsent(event.projectId(),
                        id -> Set.copyOf(projectRepository.findParticipants(id, userIds)));
            }
        }
        Map<Long, Set<LiveChange>> changes = new HashMap<>();
        for (User user : userRepository.findWithRoleByIdIn(userIds)) {
            if (user.canSignIn()) {
                Actor actor = Actor.from(user);
                changes.put(user.getId(), events.stream()
                        .filter(e -> mayHear(actor, user, e, participants.getOrDefault(e.projectId(), Set.of())))
                        .map(LiveEvent::change).collect(Collectors.toCollection(LinkedHashSet::new)));
            }
        }
        return changes;
    }

    /** Leaves out users who cannot hear of any of the events. Chat messages, for example, name who they are for. */
    static Set<Long> concerned(Set<Long> userIds, List<LiveEvent> events) {
        Set<Long> named = new HashSet<>();
        for (LiveEvent event : events) {
            if (event.everyone() || event.projectId() != null || event.departmentId() != null
                    || event.permission() != null) {
                return userIds;
            }
            named.addAll(event.userIds());
        }
        named.retainAll(userIds);
        return named;
    }

    private static boolean mayHear(Actor actor, User user, LiveEvent event, Set<Long> participants) {
        return event.everyone()
                || event.userIds().contains(actor.userId())
                || event.projectId() != null && actor.permissions().contains(viewPermission(event.resource()))
                        && (ProjectAccess.canAccessAll(actor) || participants.contains(actor.userId()))
                || event.departmentId() != null && user.getDepartment() != null
                        && event.departmentId().equals(user.getDepartment().getId())
                || event.permission() != null && actor.permissions().contains(event.permission())
                        && actor.level() < event.level();
    }

    private static String viewPermission(LiveResource resource) {
        return resource == LiveResource.TASK || resource == LiveResource.COMMENT
                ? PermissionCode.TASK_VIEW : PermissionCode.PROJECT_VIEW;
    }
}
