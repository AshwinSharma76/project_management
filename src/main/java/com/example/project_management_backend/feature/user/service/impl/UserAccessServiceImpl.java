package com.example.project_management_backend.feature.user.service.impl;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.permission.entity.Permission;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.user.dto.UserAccessRequest;
import com.example.project_management_backend.feature.user.dto.UserAccessResponse;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.example.project_management_backend.feature.user.service.UserAccessService;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class UserAccessServiceImpl implements UserAccessService {

    private final UserRepository userRepository;
    private final PermissionRepository permissionRepository;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    @Transactional(readOnly = true)
    public UserAccessResponse get(Long userId) {
        return UserAccessResponse.from(findManageable(userId, actorWith(PermissionCode.USER_VIEW)),
                permissionRepository.findAllByOrderByIdAsc());
    }

    @Override
    public UserAccessResponse set(Long userId, UserAccessRequest request) {
        Actor actor = actorWith(PermissionCode.USER_ACCESS_MANAGE);
        userRepository.lock(userId);
        User user = findManageable(userId, actor);
        if (!Collections.disjoint(request.given(), request.taken())) {
            throw new BadRequestException("A permission cannot be given and taken at the same time");
        }
        List<Permission> all = permissionRepository.findAllByOrderByIdAsc();
        Map<String, Boolean> wanted = new HashMap<>();
        all.stream().filter(p -> request.given().contains(p.getId())).forEach(p -> wanted.put(p.getCode(), true));
        all.stream().filter(p -> request.taken().contains(p.getId())).forEach(p -> wanted.put(p.getCode(), false));
        if (wanted.size() != request.given().size() + request.taken().size()) {
            throw new NotFoundException("One or more permissions were not found");
        }
        // Nobody can hand out a permission they do not hold themselves. Giving back what was taken is the same.
        all.stream().map(Permission::getCode)
                .filter(code -> rank(wanted.get(code)) > rank(user.getAccess().get(code)))
                .forEach(actor::requirePermission);
        user.changeAccess(wanted);
        userRepository.saveAndFlush(user);
        livePublisher.publish(LiveEvent.of(LiveResource.USER, userId).toUsers(userId)
                .toPermissionAbove(PermissionCode.USER_VIEW, user.getRole().getLevel()));
        log.info("User access changed: userId={}, given={}, taken={}, byUserId={}",
                userId, request.given(), request.taken(), actor.userId());
        return UserAccessResponse.from(user, all);
    }

    /** Taken, as in the role, given. */
    private static int rank(Boolean given) {
        return given == null ? 1 : given ? 2 : 0;
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    private User findManageable(Long id, Actor actor) {
        User user = userRepository.findWithRoleById(id).filter(u -> !u.getRole().isAdministrator())
                .orElseThrow(() -> new NotFoundException("User " + id + " was not found"));
        actor.requireAuthorityOver(user.getRole().getLevel());
        return user;
    }
}
