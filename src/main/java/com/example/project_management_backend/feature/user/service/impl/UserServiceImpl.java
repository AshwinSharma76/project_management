package com.example.project_management_backend.feature.user.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.attendance.entity.Shift;
import com.example.project_management_backend.feature.attendance.repository.ShiftRepository;
import com.example.project_management_backend.feature.auth.repository.RefreshTokenRepository;
import com.example.project_management_backend.feature.auth.service.LoginLockService;
import com.example.project_management_backend.feature.auth.service.PasswordResetService;
import com.example.project_management_backend.feature.chat.repository.ChatMemberRepository;
import com.example.project_management_backend.feature.department.entity.Department;
import com.example.project_management_backend.feature.department.repository.DepartmentRepository;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.dto.ChangeOwnEmailRequest;
import com.example.project_management_backend.feature.user.dto.ChangeOwnPasswordRequest;
import com.example.project_management_backend.feature.user.dto.CreateUserRequest;
import com.example.project_management_backend.feature.user.dto.EmploymentRequest;
import com.example.project_management_backend.feature.user.dto.UserRequest;
import com.example.project_management_backend.feature.user.dto.UserResponse;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.example.project_management_backend.feature.user.service.HandoverService;
import com.example.project_management_backend.feature.user.service.UserService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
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
    private static final SortFields SORT = new SortFields("fullName", "u.id")
            .text("fullName", "u.fullName").text("username", "u.username").text("email", "u.email")
            .value("role", "r.level").text("department", "d.name").text("manager", "m.fullName")
            .optional("joiningDate", "u.joiningDate").value("createdAt", "u.createdAt");

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final ChatMemberRepository chatMemberRepository;
    private final LoginLockService loginLockService;
    private final PasswordResetService passwordResetService;
    private final HandoverService handoverService;
    private final DepartmentRepository departmentRepository;
    private final ShiftRepository shiftRepository;
    private final PasswordEncoder passwordEncoder;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    public UserResponse create(CreateUserRequest request) {
        Actor actor = actorWith(PermissionCode.USER_CREATE);
        Role role = findAssignableRole(request.roleId(), actor);
        requireFreeLogins(request.username(), request.email(), NOBODY);
        User user = new User(request.fullName(), request.username(), request.email(),
                passwordEncoder.encode(request.password()), role);
        setEmployment(user, request.employment());
        userRepository.saveAndFlush(user);
        tell(user, role.getLevel());
        log.info("User created: id={}, roleId={}, byUserId={}", user.getId(), role.getId(), actor.userId());
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    @Override
    public PageResponse<UserResponse> list(Long roleId, Long departmentId, Boolean active, ListQuery query) {
        Actor actor = actorWith(PermissionCode.USER_VIEW);
        return PageResponse.from(userRepository
                .search(actor.level(), roleId, departmentId, active, query.pattern(), query.pageable(SORT))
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
        tell(user, user.getRole().getLevel());
        log.info("User updated: id={}, byUserId={}", id, actor.userId());
        return UserResponse.from(user);
    }

    @Override
    public UserResponse changeEmployment(Long id, EmploymentRequest request) {
        Actor actor = actorWith(PermissionCode.USER_UPDATE);
        User user = findManageable(id, actor);
        User oldManager = user.getManager();
        Department oldDepartment = user.getDepartment();
        setEmployment(user, request);
        userRepository.saveAndFlush(user);
        tell(user, user.getRole().getLevel());
        if (oldManager != user.getManager() || oldDepartment != user.getDepartment()) {
            // Their leave moves to another inbox and another calendar
            LiveEvent leave = LiveEvent.of(LiveResource.LEAVE, null).toUsers(id,
                    oldManager == null ? null : oldManager.getId(),
                    user.getManager() == null ? null : user.getManager().getId());
            livePublisher.publish(leave.toDepartment(oldDepartment));
            livePublisher.publish(leave.toDepartment(user.getDepartment()));
            livePublisher.publish(LiveEvent.of(LiveResource.ATTENDANCE_CORRECTION, null).toUsers(
                    oldManager == null ? null : oldManager.getId(),
                    user.getManager() == null ? null : user.getManager().getId()));
        }
        log.info("User employment changed: id={}, departmentId={}, managerId={}, joiningDate={}, byUserId={}",
                id, request.departmentId(), request.managerId(), request.joiningDate(), actor.userId());
        return UserResponse.from(user);
    }

    @Override
    public UserResponse changeRole(Long id, Long roleId) {
        Actor actor = actorWith(PermissionCode.USER_UPDATE);
        User user = findManageable(id, actor);
        Role role = findAssignableRole(roleId, actor);
        Role oldRole = user.getRole();
        user.changeRole(role);
        userRepository.saveAndFlush(user);
        tell(user, Math.max(oldRole.getLevel(), role.getLevel()));
        log.info("User role changed: id={}, roleId={}->{}, byUserId={}", id, oldRole.getId(), roleId, actor.userId());
        return UserResponse.from(user);
    }

    @Override
    public UserResponse changeStatus(Long id, boolean active, boolean ignoreOpenWork) {
        Actor actor = actorWith(PermissionCode.USER_STATUS);
        userRepository.lock(id); // not while the work is being handed over
        User user = findManageable(id, actor);
        if (!active && user.isActive() && !ignoreOpenWork) {
            handoverService.requireNothingLeft(user);
        }
        user.setActive(active);
        userRepository.saveAndFlush(user);
        UserResponse response = UserResponse.from(user);
        if (!active) {
            refreshTokenRepository.revokeAllOfUser(id);
            chatMemberRepository.passOnGroups(id);
        }
        tell(user, user.getRole().getLevel());
        log.info("User status changed: id={}, active={}, ignoreOpenWork={}, byUserId={}",
                id, active, ignoreOpenWork, actor.userId());
        return response;
    }

    @Override
    public void resetPassword(Long id, String newPassword) {
        Actor actor = actorWith(PermissionCode.USER_UPDATE);
        setPassword(findManageable(id, actor), newPassword);
        log.info("Password reset: userId={}, byUserId={}", id, actor.userId());
    }

    @Override
    public UserResponse changeOwnEmail(ChangeOwnEmailRequest request) {
        // Everybody else has somebody above who can do it
        if (currentActorProvider.current().level() != Role.ADMINISTRATOR_LEVEL) {
            throw new AccessDeniedException("Ask an administrator to change your email address");
        }
        User user = findSelf(request.currentPassword());
        requireFreeLogins(user.getUsername(), request.email(), user.getId());
        user.update(user.getFullName(), user.getUsername(), request.email());
        userRepository.saveAndFlush(user);
        tell(user, user.getRole().getLevel());
        log.info("Own email changed: userId={}", user.getId());
        return UserResponse.from(user);
    }

    /** A wrong OTP must stay counted, so it does not roll back. */
    @Override
    @Transactional(noRollbackFor = BadRequestException.class)
    public void changeOwnPassword(ChangeOwnPasswordRequest request) {
        User user = findSelf(request.currentPassword());
        if (passwordResetService.isAvailable()) {
            if (request.otp() == null) {
                throw new BadRequestException("Ask for an OTP first and send it with the new password");
            }
            passwordResetService.useOtp(user, request.otp());
        }
        setPassword(user, request.newPassword());
        log.info("Own password changed: userId={}", user.getId());
    }

    private User findSelf(String currentPassword) {
        User user = userRepository.findWithRoleById(currentActorProvider.current().userId()).orElseThrow();
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            log.warn("Change of the own account refused, current password is wrong: userId={}", user.getId());
            throw new BadRequestException("Current password is wrong");
        }
        return user;
    }

    /** Ends all sessions, so somebody who knew the old password cannot stay logged in. */
    private void setPassword(User user, String newPassword) {
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        userRepository.saveAndFlush(user);
        refreshTokenRepository.revokeAllOfUser(user.getId());
        loginLockService.unlock(user.getId());
    }

    private void tell(User user, int level) {
        livePublisher.publish(LiveEvent.of(LiveResource.USER, user.getId()).toUsers(user.getId())
                .toPermissionAbove(PermissionCode.USER_VIEW, level));
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }

    /** The administrator is treated like an account that does not exist, also for the administrator. */
    private User findManageable(Long id, Actor actor) {
        User user = userRepository.findWithRoleById(id).filter(u -> !u.getRole().isAdministrator())
                .orElseThrow(() -> new NotFoundException("User " + id + " was not found"));
        actor.requireAuthorityOver(user.getRole().getLevel());
        return user;
    }

    private void setEmployment(User user, EmploymentRequest request) {
        LocalDate joining = request.joiningDate();
        if (joining != null && (joining.getYear() < 1950 || joining.isAfter(LocalDate.now().plusYears(1)))) {
            throw new BadRequestException("The joining date must be between 1950 and one year from now");
        }
        user.changeEmployment(findDepartment(request.departmentId(), user),
                findManager(request.managerId(), user), joining);
        user.changeShift(findShift(request.shiftId(), user));
    }

    private Department findDepartment(Long id, User user) {
        if (id == null) {
            return null;
        }
        Department department = departmentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Department " + id + " was not found"));
        if (!department.isActive() && department != user.getDepartment()) {
            throw new ConflictException("Department " + id + " is not active");
        }
        return department;
    }

    private Shift findShift(Long id, User user) {
        if (id == null) {
            return null;
        }
        Shift shift = shiftRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Shift " + id + " was not found"));
        if (!shift.isActive() && shift != user.getShift()) {
            throw new ConflictException("Shift " + id + " is not active");
        }
        return shift;
    }

    /** A manager has more authority than the user. That also rules out circles. */
    private User findManager(Long id, User user) {
        if (id == null) {
            return null;
        }
        User manager = userRepository.findWithRoleById(id)
                .orElseThrow(() -> new NotFoundException("User " + id + " was not found"));
        if (manager.getRole().getLevel() >= user.getRole().getLevel()) {
            throw new ConflictException("The manager must have a higher role than the user");
        }
        if (!manager.canSignIn() && manager != user.getManager()) {
            throw new ConflictException("User " + id + " is not active");
        }
        return manager;
    }

    private Role findAssignableRole(Long roleId, Actor actor) {
        Role role = roleRepository.findById(roleId).filter(r -> !r.isAdministrator())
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
