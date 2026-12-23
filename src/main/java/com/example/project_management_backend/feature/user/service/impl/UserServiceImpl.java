package com.example.project_management_backend.feature.user.service.impl;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SearchText;
import com.example.project_management_backend.feature.auth.repository.RefreshTokenRepository;
import com.example.project_management_backend.feature.auth.service.LoginLockService;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.dto.ChangeOwnPasswordRequest;
import com.example.project_management_backend.feature.user.dto.CreateUserRequest;
import com.example.project_management_backend.feature.user.dto.UserRequest;
import com.example.project_management_backend.feature.user.dto.UserResponse;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.example.project_management_backend.feature.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Actors only manage users strictly below their own level. That also stops them from changing their own role
 * or status, because nobody is below themselves.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class UserServiceImpl implements UserService {

    private static final long NOBODY = -1;

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final LoginLockService loginLockService;
    private final PasswordEncoder passwordEncoder;
    private final CurrentActorProvider currentActorProvider;

    @Override
    public UserResponse create(CreateUserRequest request) {
        Actor actor = actorWith(PermissionCode.USER_CREATE);
        Role role = findAssignableRole(request.roleId(), actor);
        requireFreeLogins(request.username(), request.email(), NOBODY);
        User user = userRepository.saveAndFlush(new User(request.fullName(), request.username(), request.email(),
                passwordEncoder.encode(request.password()), role));
        log.info("User created: id={}, roleId={}, byUserId={}", user.getId(), role.getId(), actor.userId());
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    @Override
    public PageResponse<UserResponse> list(String search, Long roleId, Boolean active, int page, int size) {
        Actor actor = actorWith(PermissionCode.USER_VIEW);
        PageRequest pageable = PageRequest.of(page, size, Sort.by("fullName", "id"));
        return PageResponse.from(userRepository
                .search(actor.level(), roleId, active, SearchText.toLikePattern(search), pageable)
                .map(UserResponse::from));
    }

    @Transactional(readOnly = true)
    @Override
    public UserResponse get(Long id) {
        return UserResponse.from(findManageable(id, actorWith(PermissionCode.USER_VIEW)));
    }

    @Override
    public UserResponse update(Long id, UserRequest request) {
        Actor actor = actorWith(PermissionCode.USER_UPDATE);
        User user = findManageable(id, actor);
        requireFreeLogins(request.username(), request.email(), id);
        user.update(request.fullName(), request.username(), request.email());
        userRepository.saveAndFlush(user);
        log.info("User updated: id={}, byUserId={}", id, actor.userId());
        return UserResponse.from(user);
    }

    @Override
    public UserResponse changeRole(Long id, Long roleId) {
        Actor actor = actorWith(PermissionCode.USER_UPDATE);
        User user = findManageable(id, actor);
        Role role = findAssignableRole(roleId, actor);
        Long oldRoleId = user.getRole().getId();
        user.changeRole(role);
        userRepository.saveAndFlush(user);
        log.info("User role changed: id={}, roleId={}->{}, byUserId={}", id, oldRoleId, roleId, actor.userId());
        return UserResponse.from(user);
    }

    @Override
    public UserResponse changeStatus(Long id, boolean active) {
        Actor actor = actorWith(PermissionCode.USER_STATUS);
        User user = findManageable(id, actor);
        user.setActive(active);
        userRepository.saveAndFlush(user);
        UserResponse response = UserResponse.from(user);
        if (!active) {
            refreshTokenRepository.revokeAllOfUser(id);
        }
        log.info("User status changed: id={}, active={}, byUserId={}", id, active, actor.userId());
        return response;
    }

    @Override
    public void resetPassword(Long id, String newPassword) {
        Actor actor = actorWith(PermissionCode.USER_UPDATE);
        setPassword(findManageable(id, actor), newPassword);
        log.info("Password reset: userId={}, byUserId={}", id, actor.userId());
    }

    @Override
    public void changeOwnPassword(ChangeOwnPasswordRequest request) {
        Actor actor = currentActorProvider.current();
        User user = userRepository.findWithRoleById(actor.userId()).orElseThrow();
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            log.warn("Password change refused, current password is wrong: userId={}", actor.userId());
            throw new BadRequestException("Current password is wrong");
        }
        setPassword(user, request.newPassword());
        log.info("Own password changed: userId={}", actor.userId());
    }

    /** Ends all sessions, so somebody who knew the old password cannot stay logged in. */
    private void setPassword(User user, String newPassword) {
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        userRepository.saveAndFlush(user);
        refreshTokenRepository.revokeAllOfUser(user.getId());
        loginLockService.unlock(user.getId());
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    private User findManageable(Long id, Actor actor) {
        User user = userRepository.findWithRoleById(id)
                .orElseThrow(() -> new NotFoundException("User " + id + " was not found"));
        actor.requireAuthorityOver(user.getRole().getLevel());
        return user;
    }

    private Role findAssignableRole(Long roleId, Actor actor) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new NotFoundException("Role " + roleId + " was not found"));
        actor.requireAuthorityOver(role.getLevel());
        if (!role.isActive()) {
            throw new ConflictException("Role " + roleId + " is not active");
        }
        return role;
    }

    private void requireFreeLogins(String username, String email, long exceptId) {
        if (userRepository.isLoginTaken(username, exceptId)) {
            throw new ConflictException("Username is already in use");
        }
        if (userRepository.isLoginTaken(email, exceptId)) {
            throw new ConflictException("Email is already in use");
        }
    }
}
