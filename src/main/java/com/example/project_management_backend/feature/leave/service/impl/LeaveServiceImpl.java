package com.example.project_management_backend.feature.leave.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.attendance.service.AttendanceRules;
import com.example.project_management_backend.feature.leave.dto.AbsenceResponse;
import com.example.project_management_backend.feature.leave.dto.ApplyLeaveRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveBalanceResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveDatesRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveDetailsResponse;
import com.example.project_management_backend.feature.leave.dto.LeavePreviewResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveResponse;
import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.leave.entity.LeaveSlot;
import com.example.project_management_backend.feature.leave.entity.LeaveType;
import com.example.project_management_backend.feature.leave.enums.HalfDay;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import com.example.project_management_backend.feature.leave.repository.LeaveRequestRepository;
import com.example.project_management_backend.feature.leave.repository.LeaveSlotRepository;
import com.example.project_management_backend.feature.leave.repository.LeaveTypeRepository;
import com.example.project_management_backend.feature.leave.service.LeaveAccess;
import com.example.project_management_backend.feature.leave.service.LeaveBalanceService;
import com.example.project_management_backend.feature.leave.service.LeaveDays;
import com.example.project_management_backend.feature.leave.service.LeaveLock;
import com.example.project_management_backend.feature.leave.service.LeaveService;
import com.example.project_management_backend.feature.leave.service.WorkCalendar;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class LeaveServiceImpl implements LeaveService {

    private static final int MAX_CALENDAR_DAYS = 100;
    private static final LocalDate FIRST_DATE = LocalDate.of(2000, 1, 1);
    private static final LocalDate LAST_DATE = LocalDate.of(2100, 12, 31);

    private static final SortFields SORT = sortFields();
    private static final SortFields TEAM_SORT = sortFields().text("user", "u.fullName");

    private final LeaveRequestRepository requestRepository;
    private final LeaveSlotRepository slotRepository;
    private final LeaveTypeRepository typeRepository;
    private final UserRepository userRepository;
    private final TaskRepository taskRepository;
    private final LeaveBalanceService balanceService;
    private final LeaveAccess leaveAccess;
    private final LeaveLock leaveLock;
    private final WorkCalendar calendar;
    private final AttendanceRules attendanceRules;
    private final NotificationService notificationService;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    /** A checked leave that could be saved. */
    private record Plan(User user, LeaveType type, List<LocalDate> workdays, LeavePreviewResponse preview) {
    }

    @Override
    @Transactional(readOnly = true)
    public LeavePreviewResponse preview(LeaveDatesRequest request) {
        return check(request).preview();
    }

    @Override
    public LeaveResponse apply(ApplyLeaveRequest request) {
        leaveLock.acquire();
        Plan plan = check(request.dates());
        LeaveRequest leave = new LeaveRequest(plan.user(), plan.type(), request.startDate(), request.endDate(),
                request.halfDay(), plan.preview().days(), request.reason().trim());
        boolean automatic = leaveAccess.isHighest(plan.user());
        if (automatic) {
            leave.decide(LeaveStatus.APPROVED, null, "Approved automatically: nobody is above this user");
        }
        requestRepository.save(leave);
        for (LocalDate date : plan.workdays()) {
            for (HalfDay half : halves(request.halfDay())) {
                slotRepository.save(new LeaveSlot(leave, date, half));
            }
        }
        slotRepository.flush();
        if (automatic) {
            recalculateAttendance(leave);
        }
        tell(leave, automatic);
        log.info("Leave requested: id={}, userId={}, leaveTypeId={}, {} to {}, days={}, status={}", leave.getId(),
                plan.user().getId(), plan.type().getId(), leave.getStartDate(), leave.getEndDate(), leave.getDays(),
                leave.getStatus());
        if (!automatic) {
            List<User> approvers = leaveAccess.approversOf(plan.user());
            if (approvers.isEmpty()) {
                log.warn("Nobody can decide on leave: id={}, userId={}", leave.getId(), plan.user().getId());
            }
            notificationService.leaveChanged(plan.user(), leave, NotificationType.LEAVE_REQUESTED, approvers);
        }
        return LeaveResponse.from(leave);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<LeaveResponse> mine(LeaveStatus status, Long leaveTypeId, ListQuery query) {
        return PageResponse.from(requestRepository
                .findMine(currentActorProvider.current().userId(), status, leaveTypeId, query.pattern(),
                        query.pageable(SORT))
                .map(LeaveResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public LeaveDetailsResponse get(Long id) {
        Actor actor = currentActorProvider.current();
        LeaveRequest leave = find(id);
        User user = leave.getUser();
        if (user.getId().equals(actor.userId())) {
            return new LeaveDetailsResponse(LeaveResponse.from(leave), false, List.of(), List.of());
        }
        requireDecider(actor, leave);
        List<AbsenceResponse> away = requestRepository.findColleaguesAway(user.getId(),
                user.getDepartment() == null ? null : user.getDepartment().getId(),
                user.getManager() == null ? null : user.getManager().getId(),
                leave.getStartDate(), leave.getEndDate()).stream().map(AbsenceResponse::from).toList();
        List<LeaveDetailsResponse.TaskDue> tasks = !actor.permissions().contains(PermissionCode.TASK_VIEW) ? List.of()
                : taskRepository.findDueBetween(user.getId(), leave.getStartDate(), leave.getEndDate(),
                        ProjectAccess.canAccessAll(actor), actor.userId())
                        .stream().map(LeaveDetailsResponse.TaskDue::from).toList();
        return new LeaveDetailsResponse(LeaveResponse.from(leave), leave.getStatus() == LeaveStatus.PENDING, away,
                tasks);
    }

    @Override
    public LeaveResponse cancel(Long id) {
        Actor actor = currentActorProvider.current();
        leaveLock.acquire();
        LeaveRequest leave = find(id);
        boolean own = leave.getUser().getId().equals(actor.userId());
        if (!own) {
            requireDecider(actor, leave);
            actor.requirePermission(PermissionCode.LEAVE_POLICY_MANAGE);
        }
        boolean approved = leave.getStatus() == LeaveStatus.APPROVED;
        if (!approved && leave.getStatus() != LeaveStatus.PENDING) {
            throw alreadyDone(leave);
        }
        if (own && approved && !leaveAccess.isHighest(leave.getUser())
                && !leave.getStartDate().isAfter(calendar.today())) {
            throw new ConflictException("This leave has already started. Ask an administrator to cancel it.");
        }
        User canceller = userRepository.findById(actor.userId()).orElseThrow();
        leave.cancel(canceller);
        finish(leave);
        if (approved) {
            recalculateAttendance(leave);
        }
        tell(leave, approved);
        log.info("Leave cancelled: id={}, userId={}, wasApproved={}, byUserId={}",
                id, leave.getUser().getId(), approved, actor.userId());
        notificationService.leaveChanged(canceller, leave, NotificationType.LEAVE_CANCELLED,
                own ? leaveAccess.approversOf(leave.getUser()) : List.of(leave.getUser()));
        return LeaveResponse.from(leave);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<LeaveResponse> team(LeaveStatus status, Long userId, Long departmentId, Long leaveTypeId,
            LocalDate from, LocalDate to, ListQuery query) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.LEAVE_APPROVE);
        LocalDate first = from == null ? FIRST_DATE : from;
        LocalDate last = to == null ? LAST_DATE : to;
        requireOrder(first, last);
        return PageResponse.from(requestRepository.findTeam(actor.level(), LeaveAccess.decidesOnAll(actor),
                actor.userId(), status, userId, departmentId, leaveTypeId, first, last, query.pattern(),
                query.pageable(TEAM_SORT))
                .map(LeaveResponse::from));
    }

    @Override
    public LeaveResponse approve(Long id, String note) {
        return decide(id, LeaveStatus.APPROVED, note, NotificationType.LEAVE_APPROVED);
    }

    @Override
    public LeaveResponse reject(Long id, String note) {
        return decide(id, LeaveStatus.REJECTED, note, NotificationType.LEAVE_REJECTED);
    }

    private LeaveResponse decide(Long id, LeaveStatus status, String note, NotificationType type) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.LEAVE_APPROVE);
        leaveLock.acquire();
        LeaveRequest leave = find(id);
        requireDecider(actor, leave);
        if (leave.getStatus() != LeaveStatus.PENDING) {
            throw alreadyDone(leave);
        }
        User decider = userRepository.findById(actor.userId()).orElseThrow();
        leave.decide(status, decider, note == null || note.isBlank() ? null : note.trim());
        if (status == LeaveStatus.REJECTED) {
            finish(leave);
        }
        requestRepository.flush();
        if (status == LeaveStatus.APPROVED) {
            recalculateAttendance(leave);
        }
        tell(leave, status == LeaveStatus.APPROVED);
        log.info("Leave decided: id={}, userId={}, status={}, byUserId={}",
                id, leave.getUser().getId(), status, actor.userId());
        notificationService.leaveChanged(decider, leave, type, List.of(leave.getUser()));
        return LeaveResponse.from(leave);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AbsenceResponse> calendar(LocalDate from, LocalDate to) {
        Actor actor = currentActorProvider.current();
        LocalDate first = from != null ? from : (to == null ? calendar.today() : to).withDayOfMonth(1);
        LocalDate last = to != null ? to : first.withDayOfMonth(first.lengthOfMonth());
        requireOrder(first, last);
        if (ChronoUnit.DAYS.between(first, last) >= MAX_CALENDAR_DAYS) {
            throw new BadRequestException("At most " + MAX_CALENDAR_DAYS + " days at once");
        }
        User user = userRepository.findById(actor.userId()).orElseThrow();
        return requestRepository.findForCalendar(actor.userId(),
                user.getDepartment() == null ? null : user.getDepartment().getId(), actor.level(),
                actor.permissions().contains(PermissionCode.LEAVE_APPROVE), LeaveAccess.decidesOnAll(actor),
                first, last).stream().map(AbsenceResponse::from).toList();
    }

    /** All rules for a new leave. */
    private Plan check(LeaveDatesRequest request) {
        User user = userRepository.findWithRoleById(currentActorProvider.current().userId()).orElseThrow();
        LeaveType type = typeRepository.findById(request.leaveTypeId()).filter(LeaveType::isActive)
                .orElseThrow(() -> new NotFoundException("Leave type " + request.leaveTypeId() + " was not found"));
        LocalDate start = request.startDate();
        LocalDate end = request.endDate();
        requireValidDates(request, user, type);

        List<LocalDate> workdays = new ArrayList<>();
        List<LeavePreviewResponse.SkippedDay> skipped = new ArrayList<>();
        Map<LocalDate, String> holidays = calendar.holidays(start, end);
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            if (holidays.containsKey(date)) {
                skipped.add(new LeavePreviewResponse.SkippedDay(date, holidays.get(date)));
            } else if (calendar.isWeekend(date)) {
                skipped.add(new LeavePreviewResponse.SkippedDay(date, "Weekend"));
            } else {
                workdays.add(date);
            }
        }
        if (workdays.isEmpty()) {
            throw new BadRequestException("These dates are already free: they are a weekend or a holiday");
        }
        List<HalfDay> halves = halves(request.halfDay());
        slotRepository.findByUserIdAndDateBetweenOrderByDateAscHalfAsc(user.getId(), start, end).stream()
                .filter(s -> halves.contains(s.getHalf())).findFirst().ifPresent(s -> {
                    throw new ConflictException("You already have a leave on " + s.getDate());
                });

        Map<Integer, Long> workdaysByYear = workdays.stream()
                .collect(Collectors.groupingBy(calendar::leaveYear, TreeMap::new, Collectors.counting()));
        List<LeavePreviewResponse.YearBalance> balances = new ArrayList<>();
        workdaysByYear.forEach((year, count) -> {
            BigDecimal days = LeaveDays.ofSlots(count * halves.size());
            LeaveBalanceResponse balance = balanceService.calculate(user, type, year);
            if (!balance.allowed()) {
                throw new ConflictException(type.getName() + " is not available for your department");
            }
            BigDecimal before = balance.remaining();
            if (before != null && before.compareTo(days) < 0) {
                throw new ConflictException("Not enough " + type.getName() + " for " + year + ": "
                        + days.toPlainString() + " days needed, " + before.toPlainString() + " left");
            }
            balances.add(new LeavePreviewResponse.YearBalance(
                    year, days, before, before == null ? null : before.subtract(days)));
        });
        BigDecimal total = LeaveDays.ofSlots((long) workdays.size() * halves.size());
        return new Plan(user, type, workdays, new LeavePreviewResponse(total, skipped, balances));
    }

    private void requireValidDates(LeaveDatesRequest request, User user, LeaveType type) {
        LocalDate start = request.startDate();
        LocalDate today = calendar.today();
        requireOrder(start, request.endDate());
        if (request.halfDay() != null && !start.equals(request.endDate())) {
            throw new BadRequestException("A half day must start and end on the same date");
        }
        if (start.isBefore(today.minusDays(type.getBackdateDays()))) {
            throw new BadRequestException(type.getBackdateDays() == 0
                    ? type.getName() + " cannot start in the past"
                    : type.getName() + " can start at most " + type.getBackdateDays() + " days ago");
        }
        if (request.endDate().isAfter(today.plusYears(1))) {
            throw new BadRequestException("Leave can be requested at most one year ahead");
        }
        if (user.getJoiningDate() != null && start.isBefore(user.getJoiningDate())) {
            throw new BadRequestException("Leave cannot start before the joining date " + user.getJoiningDate());
        }
    }

    private static SortFields sortFields() {
        return new SortFields("createdAt,desc", "r.id").value("createdAt", "r.createdAt")
                .value("startDate", "r.startDate").value("endDate", "r.endDate").value("days", "r.days")
                .constant("status", "r.status", LeaveStatus.values()).text("leaveType", "r.leaveType.name");
    }

    private static void requireOrder(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BadRequestException("The end date cannot be before the start date");
        }
    }

    private static List<HalfDay> halves(HalfDay half) {
        return half == null ? List.of(HalfDay.values()) : List.of(half);
    }

    private LeaveRequest find(Long id) {
        return requestRepository.findWithDetailsById(id).orElseThrow(() -> notFound(id));
    }

    /** Others get the same answer as for an id that does not exist. */
    private void requireDecider(Actor actor, LeaveRequest leave) {
        if (!leaveAccess.mayDecide(actor, leave.getUser())) {
            throw notFound(leave.getId());
        }
    }

    /** @param inCalendar whether colleagues see the change in the calendar */
    private void tell(LeaveRequest leave, boolean inCalendar) {
        User user = leave.getUser();
        livePublisher.publish(LiveEvent.of(LiveResource.LEAVE, leave.getId())
                .toUsers(user.getId(), user.getManager() == null ? null : user.getManager().getId())
                .toDepartment(inCalendar ? user.getDepartment() : null)
                .toPermissionAbove(PermissionCode.LEAVE_POLICY_MANAGE, user.getRole().getLevel()));
    }

    /** Gives the days back. */
    /** Whoever has the morning off is not late. The leave may cover days that are already recorded. */
    private void recalculateAttendance(LeaveRequest leave) {
        attendanceRules.recalculate(leave.getUser().getId(), leave.getStartDate(), leave.getEndDate());
    }

    private void finish(LeaveRequest leave) {
        requestRepository.flush();
        slotRepository.deleteOfRequest(leave.getId());
    }

    private static NotFoundException notFound(Long id) {
        return new NotFoundException("Leave " + id + " was not found");
    }

    private static ConflictException alreadyDone(LeaveRequest leave) {
        return new ConflictException("This leave is already " + leave.getStatus().name().toLowerCase(Locale.ROOT));
    }
}
