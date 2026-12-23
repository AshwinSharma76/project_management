package com.example.project_management_backend.feature.leave.service.impl;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.leave.dto.AdjustBalanceRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveBalanceResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveTypeSummary;
import com.example.project_management_backend.feature.leave.dto.LeaveUsage;
import com.example.project_management_backend.feature.leave.entity.LeaveAdjustment;
import com.example.project_management_backend.feature.leave.entity.LeaveLimit;
import com.example.project_management_backend.feature.leave.entity.LeaveType;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import com.example.project_management_backend.feature.leave.repository.LeaveAdjustmentRepository;
import com.example.project_management_backend.feature.leave.repository.LeaveLimitRepository;
import com.example.project_management_backend.feature.leave.repository.LeaveSlotRepository;
import com.example.project_management_backend.feature.leave.repository.LeaveTypeRepository;
import com.example.project_management_backend.feature.leave.service.LeaveAccess;
import com.example.project_management_backend.feature.leave.service.LeaveBalanceService;
import com.example.project_management_backend.feature.leave.service.LeaveDays;
import com.example.project_management_backend.feature.leave.service.LeaveLock;
import com.example.project_management_backend.feature.leave.service.WorkCalendar;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class LeaveBalanceServiceImpl implements LeaveBalanceService {

    private final LeaveTypeRepository typeRepository;
    private final LeaveLimitRepository limitRepository;
    private final LeaveSlotRepository slotRepository;
    private final LeaveAdjustmentRepository adjustmentRepository;
    private final UserRepository userRepository;
    private final LeaveAccess leaveAccess;
    private final WorkCalendar calendar;
    private final LeaveLock leaveLock;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    @Transactional(readOnly = true)
    public List<LeaveBalanceResponse> mine(Integer year) {
        User user = userRepository.findWithRoleById(currentActorProvider.current().userId()).orElseThrow();
        return calculate(user, typeRepository.findByActiveTrueOrderByIdAsc(), yearOrCurrent(year));
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaveBalanceResponse> ofUser(Long userId, Integer year) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.LEAVE_APPROVE);
        User user = userRepository.findWithRoleById(userId).filter(u -> leaveAccess.mayDecide(actor, u))
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found in your team"));
        return calculate(user, typeRepository.findByActiveTrueOrderByIdAsc(), yearOrCurrent(year));
    }

    @Override
    public List<LeaveBalanceResponse> adjust(Long userId, AdjustBalanceRequest request) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.LEAVE_POLICY_MANAGE);
        User user = userRepository.findWithRoleById(userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found"));
        actor.requireAuthorityOver(user.getRole().getLevel());
        LeaveType type = typeRepository.findById(request.leaveTypeId())
                .orElseThrow(() -> new NotFoundException("Leave type " + request.leaveTypeId() + " was not found"));
        if (request.days().signum() == 0 || !LeaveDays.isHalfStep(request.days())) {
            throw new BadRequestException("Days must be whole or half and not 0, such as 2 or -0.5");
        }
        int year = yearOrCurrent(request.year());
        leaveLock.acquire();
        if (calculate(user, type, year).entitled() == null) {
            throw new ConflictException(type.getName() + " is unlimited for this user");
        }
        adjustmentRepository.saveAndFlush(new LeaveAdjustment(user, type, year, request.days(),
                request.reason().trim(), userRepository.getReferenceById(actor.userId())));
        livePublisher.publish(LiveEvent.of(LiveResource.LEAVE, null)
                .toUsers(userId, user.getManager() == null ? null : user.getManager().getId())
                .toPermissionAbove(PermissionCode.LEAVE_POLICY_MANAGE, user.getRole().getLevel()));
        log.info("Leave balance adjusted: userId={}, leaveTypeId={}, year={}, days={}, byUserId={}",
                userId, type.getId(), year, request.days(), actor.userId());
        return calculate(user, typeRepository.findByActiveTrueOrderByIdAsc(), year);
    }

    @Override
    @Transactional(readOnly = true)
    public LeaveBalanceResponse calculate(User user, LeaveType type, int year) {
        return calculate(user, List.of(type), year).get(0);
    }

    private List<LeaveBalanceResponse> calculate(User user, List<LeaveType> types, int year) {
        Map<Long, LeaveLimit> limits = user.getDepartment() == null ? Map.of()
                : limitRepository.findByDepartmentId(user.getDepartment().getId()).stream()
                        .collect(Collectors.toMap(l -> l.getLeaveType().getId(), Function.identity()));
        List<LeaveUsage> usage =
                slotRepository.countUsed(user.getId(), calendar.yearStart(year), calendar.yearEnd(year));
        Map<Long, BigDecimal> adjustments = adjustmentRepository.findByUserIdAndYear(user.getId(), year).stream()
                .collect(Collectors.toMap(a -> a.getLeaveType().getId(), LeaveAdjustment::getDays, BigDecimal::add));
        return types.stream().map(type -> {
            LeaveLimit limit = limits.get(type.getId());
            BigDecimal adjusted = adjustments.getOrDefault(type.getId(), LeaveDays.ZERO);
            BigDecimal used = usedDays(usage, type, LeaveStatus.APPROVED);
            BigDecimal pending = usedDays(usage, type, LeaveStatus.PENDING);
            // Extra days for one user also count when the department does not get this type
            boolean allowed = limit == null || limit.isAllowed() || adjusted.signum() > 0;
            BigDecimal perYear = limit == null ? type.getDaysPerYear()
                    : limit.isAllowed() ? limit.getDaysPerYear() : LeaveDays.ZERO;
            BigDecimal entitled = perYear == null ? null
                    : LeaveDays.share(perYear, monthsInYear(user.getJoiningDate(), year));
            BigDecimal remaining = entitled == null ? null
                    : entitled.add(adjusted).subtract(used).subtract(pending).max(LeaveDays.ZERO);
            return new LeaveBalanceResponse(LeaveTypeSummary.from(type), year, allowed, entitled, adjusted, used,
                    pending, remaining);
        }).toList();
    }

    /** Months of the leave year the user is there, the joining month included. */
    private long monthsInYear(LocalDate joiningDate, int year) {
        if (joiningDate == null || joiningDate.isBefore(calendar.yearStart(year))) {
            return 12;
        }
        if (joiningDate.isAfter(calendar.yearEnd(year))) {
            return 0;
        }
        return 12 - ChronoUnit.MONTHS.between(calendar.yearStart(year), joiningDate.withDayOfMonth(1));
    }

    private static BigDecimal usedDays(List<LeaveUsage> usage, LeaveType type, LeaveStatus status) {
        return LeaveDays.ofSlots(usage.stream()
                .filter(u -> u.leaveTypeId().equals(type.getId()) && u.status() == status)
                .mapToLong(LeaveUsage::slots).sum());
    }

    private int yearOrCurrent(Integer year) {
        return year == null ? calendar.leaveYear(calendar.today()) : year;
    }
}
