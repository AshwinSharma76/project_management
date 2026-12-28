package com.example.project_management_backend.feature.attendance.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.attendance.dto.AttendanceCalendarResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceDayRequest;
import com.example.project_management_backend.feature.attendance.dto.AttendanceResponse;
import com.example.project_management_backend.feature.attendance.dto.CorrectAttendanceRequest;
import com.example.project_management_backend.feature.attendance.dto.DayEntryResponse;
import com.example.project_management_backend.feature.attendance.dto.DayStats;
import com.example.project_management_backend.feature.attendance.dto.MonthResponse;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.attendance.repository.AttendanceRepository;
import com.example.project_management_backend.feature.attendance.service.AttendanceRules;
import com.example.project_management_backend.feature.attendance.service.AttendanceService;
import com.example.project_management_backend.feature.leave.entity.LeaveSlot;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import com.example.project_management_backend.feature.leave.repository.LeaveSlotRepository;
import com.example.project_management_backend.feature.leave.service.WorkCalendar;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional
public class AttendanceServiceImpl implements AttendanceService {

    private static final SortFields SORT = new SortFields("date,desc", "a.id").then("u.fullName")
            .value("date", "a.workDate").text("user", "u.fullName").optional("checkInAt", "a.checkInAt")
            .optional("checkOutAt", "a.checkOutAt").value("lateMinutes", "a.lateMinutes")
            .value("overtimeMinutes", "a.overtimeMinutes");

    /** For the list of one day. Users without a value come last in both directions. */
    private static final Map<String, Function<DayEntryResponse, ? extends Comparable<?>>> DAY_SORT = Map.of(
            "user", e -> e.user().fullName().toLowerCase(Locale.ROOT), "status", DayEntryResponse::status,
            "checkInAt", DayEntryResponse::checkInAt, "lateMinutes", DayEntryResponse::lateMinutes);

    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final LeaveSlotRepository leaveSlotRepository;
    private final WorkCalendar workCalendar;
    private final AttendanceRules rules;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;
    private final ZoneId zone;

    public AttendanceServiceImpl(AttendanceRepository attendanceRepository, UserRepository userRepository,
            LeaveSlotRepository leaveSlotRepository, WorkCalendar workCalendar, AttendanceRules rules,
            CurrentActorProvider currentActorProvider, LiveEventPublisher livePublisher,
            @Value("${app.time-zone}") ZoneId zone) {
        this.attendanceRepository = attendanceRepository;
        this.userRepository = userRepository;
        this.leaveSlotRepository = leaveSlotRepository;
        this.workCalendar = workCalendar;
        this.rules = rules;
        this.currentActorProvider = currentActorProvider;
        this.livePublisher = livePublisher;
        this.zone = zone;
    }

    @Override
    @Transactional(readOnly = true)
    public MonthResponse myMonth(YearMonth month) {
        YearMonth wanted = month == null ? YearMonth.now(zone) : month;
        return MonthResponse.from(wanted, attendanceRepository
                .findByUserIdAndWorkDateBetweenOrderByWorkDateAsc(
                        currentActorProvider.current().userId(), wanted.atDay(1), wanted.atEndOfMonth())
                .stream().map(AttendanceResponse::from).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public AttendanceCalendarResponse calendar(YearMonth month, Long userId) {
        Actor actor = currentActorProvider.current();
        boolean own = userId == null || userId.equals(actor.userId());
        if (!own) {
            actor.requirePermission(PermissionCode.ATTENDANCE_VIEW);
        }
        User user = userRepository.findWithRoleById(own ? actor.userId() : userId)
                .filter(u -> own || !u.getRole().isAdministrator())
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found"));
        if (!own) {
            actor.requireAuthorityOver(user.getRole().getLevel());
        }
        YearMonth wanted = month == null ? YearMonth.now(zone) : month;
        LocalDate first = wanted.atDay(1);
        LocalDate last = wanted.atEndOfMonth();
        Map<LocalDate, Attendance> present = attendanceRepository
                .findByUserIdAndWorkDateBetweenOrderByWorkDateAsc(user.getId(), first, last).stream()
                .collect(Collectors.toMap(Attendance::getWorkDate, Function.identity()));
        Map<LocalDate, List<LeaveSlot>> leave = leaveSlotRepository
                .findByUserIdAndDateBetweenOrderByDateAscHalfAsc(user.getId(), first, last).stream()
                .filter(s -> s.getRequest().getStatus() == LeaveStatus.APPROVED)
                .collect(Collectors.groupingBy(LeaveSlot::getDate));
        Map<LocalDate, String> holidays = workCalendar.holidays(first, last);
        LocalDate employedSince = employedSince(user);
        List<AttendanceCalendarResponse.Day> days = first.datesUntil(last.plusDays(1)).map(date -> {
            Attendance a = present.get(date);
            boolean worked = a != null && a.isWorked();
            List<LeaveSlot> slots = leave.getOrDefault(date, List.of());
            return new AttendanceCalendarResponse.Day(date,
                    statusOf(date, a, slots.size(), holidays.containsKey(date), employedSince),
                    otherHalf(a, slots.size()), holidays.get(date), dayLeave(slots),
                    worked ? a.getCheckInAt() : null, worked ? a.getCheckOutAt() : null,
                    worked ? a.getWorkMode() : null, worked ? a.breakTime().toMinutes() : 0,
                    worked ? a.getLateMinutes() : 0, worked ? a.getOvertimeMinutes() : 0);
        }).toList();
        Map<DayStatus, Long> totals = new EnumMap<>(DayStatus.class);
        for (DayStatus status : DayStatus.values()) {
            totals.put(status, days.stream().filter(d -> d.status() == status).count());
        }
        return new AttendanceCalendarResponse(wanted.toString(), UserSummary.from(user), totals, days);
    }

    private DayStatus statusOf(LocalDate date, Attendance attendance, int leaveHalves, boolean holiday,
            LocalDate employedSince) {
        if (attendance != null) {
            return attendance.getStatus();
        }
        if (holiday) {
            return DayStatus.HOLIDAY;
        }
        if (workCalendar.isWeekend(date)) {
            return DayStatus.WEEKEND;
        }
        if (leaveHalves == 2) {
            return DayStatus.LEAVE;
        }
        return date.isBefore(employedSince) || !date.isBefore(LocalDate.now(zone)) ? null : DayStatus.ABSENT;
    }

    /** @param attendance may be null */
    private static DayStatus otherHalf(Attendance attendance, int leaveHalves) {
        if (attendance == null || attendance.getStatus() != DayStatus.HALF_DAY) {
            return null;
        }
        return leaveHalves > 0 ? DayStatus.LEAVE : attendance.isDayOff() ? null : DayStatus.ABSENT;
    }

    private static List<AttendanceCalendarResponse.DayLeave> dayLeave(List<LeaveSlot> slots) {
        boolean wholeDay = slots.size() == 2 && slots.get(0).getRequest() == slots.get(1).getRequest();
        return slots.stream().limit(wholeDay ? 1 : 2)
                .map(s -> new AttendanceCalendarResponse.DayLeave(s.getRequest().getId(),
                        s.getRequest().getLeaveType().getName(), wholeDay ? null : s.getHalf())).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AttendanceResponse> list(LocalDate from, LocalDate to, Long userId, DayStatus status,
            WorkMode workMode, Boolean late, ListQuery query) {
        Actor actor = actorWith(PermissionCode.ATTENDANCE_VIEW);
        LocalDate last = to == null ? LocalDate.now(zone) : to;
        LocalDate first = from == null ? last : from;
        if (first.isAfter(last)) {
            throw new BadRequestException("The from date cannot be after the to date");
        }
        return PageResponse.from(attendanceRepository
                .search(actor.level(), first, last, userId, status, workMode, late, query.pattern(),
                        query.pageable(SORT))
                .map(AttendanceResponse::from));
    }

    @Override
    public AttendanceResponse correct(Long id, CorrectAttendanceRequest request) {
        Actor actor = actorWith(PermissionCode.ATTENDANCE_MANAGE);
        Attendance day = attendanceRepository.findAndLock(id)
                .orElseThrow(() -> new NotFoundException("Attendance " + id + " was not found"));
        actor.requireAuthorityOver(day.getUser().getRole().getLevel());
        if (request.checkInAt() == null && request.checkOutAt() == null && request.breaks() == null) {
            throw new BadRequestException("Send checkInAt, checkOutAt or breaks");
        }
        Instant in = request.checkInAt() == null ? day.getCheckInAt() : request.checkInAt();
        Instant out = request.checkOutAt() == null ? day.getCheckOutAt() : request.checkOutAt();
        rules.requireValidTimes(day, in, out);
        day.correct(in, out, AttendanceRules.breaks(request.breaks(), day.getBreaks(), in, out),
                userRepository.findById(actor.userId()).orElseThrow());
        rules.calculate(day);
        attendanceRepository.saveAndFlush(day);
        tell(day);
        log.info("Attendance corrected: id={}, checkInAt={}, checkOutAt={}, byUserId={}",
                id, in, out, actor.userId());
        return AttendanceResponse.from(day);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DayEntryResponse> day(LocalDate date, DayStatus status, boolean notRecorded,
            Long departmentId, ListQuery query) {
        Actor actor = actorWith(PermissionCode.ATTENDANCE_VIEW);
        LocalDate wanted = date == null ? workCalendar.today() : date;
        String search = query.search() == null ? "" : query.search().strip().toLowerCase(Locale.ROOT);
        List<DayEntryResponse> found = entries(actor, wanted, departmentId,
                workCalendar.holidays(wanted, wanted).containsKey(wanted)).stream()
                .filter(e -> status == null || e.status() == status)
                .filter(e -> !notRecorded || e.status() == null)
                .filter(e -> e.user().fullName().toLowerCase(Locale.ROOT).contains(search)
                        || e.user().username().toLowerCase(Locale.ROOT).contains(search))
                .sorted(dayOrder(query.sort())).toList();
        long first = (long) query.page() * query.size();
        return new PageResponse<>(found.stream().skip(first).limit(query.size()).toList(), query.page(),
                query.size(), found.size(), (found.size() + query.size() - 1) / query.size());
    }

    @Override
    @Transactional(readOnly = true)
    public DayStats today() {
        Actor actor = actorWith(PermissionCode.ATTENDANCE_VIEW);
        LocalDate today = workCalendar.today();
        String holiday = workCalendar.holidays(today, today).get(today);
        return DayStats.from(today, holiday, entries(actor, today, null, holiday != null));
    }

    /** Sorted by name. Leaves out users who were not employed yet. */
    private List<DayEntryResponse> entries(Actor actor, LocalDate date, Long departmentId, boolean holiday) {
        Map<Long, Attendance> recorded = attendanceRepository.findByWorkDate(date).stream()
                .collect(Collectors.toMap(a -> a.getUser().getId(), Function.identity()));
        Map<Long, List<LeaveSlot>> leave = leaveSlotRepository.findApprovedOn(date).stream()
                .collect(Collectors.groupingBy(LeaveSlot::getUserId));
        return userRepository.findActiveBelow(actor.level(), departmentId).stream()
                .filter(u -> recorded.containsKey(u.getId()) || !date.isBefore(employedSince(u)))
                .map(user -> {
                    Attendance a = recorded.get(user.getId());
                    boolean worked = a != null && a.isWorked();
                    List<LeaveSlot> slots = leave.getOrDefault(user.getId(), List.of());
                    return new DayEntryResponse(UserSummary.from(user),
                            statusOf(date, a, slots.size(), holiday, employedSince(user)),
                            otherHalf(a, slots.size()), dayLeave(slots), worked ? a.getCheckInAt() : null,
                            worked ? a.getCheckOutAt() : null, worked ? a.getWorkMode() : null,
                            worked ? a.getLateMinutes() : 0);
                }).toList();
    }

    private LocalDate employedSince(User user) {
        return user.getJoiningDate() != null ? user.getJoiningDate()
                : LocalDate.ofInstant(user.getCreatedAt(), zone);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Comparator<DayEntryResponse> dayOrder(String sort) {
        String[] parts = (sort == null || sort.isBlank() ? "user" : sort).split(",", -1);
        Function<DayEntryResponse, Comparable> value = (Function) DAY_SORT.get(parts[0].strip());
        String direction = parts.length == 1 ? "asc" : parts[1].strip().toLowerCase(Locale.ROOT);
        if (value == null || parts.length > 2 || !(direction.equals("asc") || direction.equals("desc"))) {
            throw new BadRequestException("sort must be one of user, status, checkInAt, lateMinutes, "
                    + "optionally followed by ,asc or ,desc");
        }
        Comparator<Comparable> order = direction.equals("asc") ? Comparator.naturalOrder() : Comparator.reverseOrder();
        // The entries are sorted by name already, and equal ones stay in that order
        return Comparator.comparing(value, Comparator.nullsLast(order));
    }

    @Override
    public AttendanceResponse setDay(AttendanceDayRequest request) {
        Actor actor = actorWith(PermissionCode.ATTENDANCE_MANAGE);
        User user = userRepository.findWithRoleById(request.userId())
                .filter(u -> !u.getRole().isAdministrator())
                .orElseThrow(() -> new NotFoundException("User " + request.userId() + " was not found"));
        actor.requireAuthorityOver(user.getRole().getLevel());
        requirePossible(request, user);
        Optional<Attendance> recorded = attendanceRepository.findAndLockDay(user.getId(), request.date());
        if (request.status() == null && recorded.filter(d -> d.getCheckInAt() != null).isEmpty()) {
            recorded.ifPresent(attendanceRepository::delete);
            tell(user, null);
            log.info("Attendance entry removed: userId={}, date={}, byUserId={}",
                    user.getId(), request.date(), actor.userId());
            return null;
        }
        Attendance day = recorded.orElseGet(() -> rules.newDay(user, request.date(), null, WorkMode.OFFICE));
        User editor = userRepository.findById(actor.userId()).orElseThrow();
        if (request.status() != null && request.status().isWorked()) {
            rules.requireValidTimes(day, request.checkInAt(), request.checkOutAt());
            day.correct(request.checkInAt(), request.checkOutAt(), AttendanceRules.breaks(request.breaks(),
                    day.getBreaks(), request.checkInAt(), request.checkOutAt()), editor);
            if (request.workMode() != null) {
                day.setWorkMode(request.workMode());
            }
            AttendanceRules.addHalfDayRule(day);
        }
        day.mark(request.status() == null ? DayStatus.PRESENT : request.status());
        day.setCorrectedBy(editor);
        rules.calculate(day);
        attendanceRepository.saveAndFlush(day);
        tell(day);
        log.info("Attendance written: userId={}, date={}, status={}, byUserId={}",
                user.getId(), request.date(), day.getStatus(), actor.userId());
        return AttendanceResponse.from(day);
    }

    private void requirePossible(AttendanceDayRequest request, User user) {
        DayStatus status = request.status();
        if (status == DayStatus.WEEKEND) {
            throw new BadRequestException("status must be PRESENT, HALF_DAY, ABSENT, LEAVE or HOLIDAY");
        }
        if ((status == null || !status.isWorked()) && (request.checkInAt() != null || request.checkOutAt() != null
                || request.breaks() != null && !request.breaks().isEmpty())) {
            throw new BadRequestException("Times and breaks need the status PRESENT or HALF_DAY");
        }
        if (status != null && status != DayStatus.LEAVE && status != DayStatus.HOLIDAY
                && request.date().isAfter(workCalendar.today())) {
            throw new BadRequestException("A future day can only be LEAVE or HOLIDAY");
        }
        if (user.getJoiningDate() != null && request.date().isBefore(user.getJoiningDate())) {
            throw new BadRequestException("This is before the joining date " + user.getJoiningDate());
        }
    }

    private void tell(Attendance day) {
        tell(day.getUser(), day.getId());
    }

    private void tell(User user, Long id) {
        livePublisher.publish(LiveEvent.of(LiveResource.ATTENDANCE, id).toUsers(user.getId())
                .toPermissionAbove(PermissionCode.ATTENDANCE_VIEW, user.getRole().getLevel()));
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }
}
