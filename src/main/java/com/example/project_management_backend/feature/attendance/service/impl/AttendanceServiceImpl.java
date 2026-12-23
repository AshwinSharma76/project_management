package com.example.project_management_backend.feature.attendance.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.attendance.dto.AttendanceCalendarResponse;
import com.example.project_management_backend.feature.attendance.dto.AttendanceResponse;
import com.example.project_management_backend.feature.attendance.dto.CorrectAttendanceRequest;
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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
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

    /** Allows a check-out after midnight. An older day without check-out was forgotten and needs a correction. */
    private static final Duration LONGEST_SHIFT = Duration.ofHours(16);

    private static final SortFields SORT = new SortFields("date,desc", "a.id").then("u.fullName")
            .value("date", "a.workDate").text("user", "u.fullName").value("checkInAt", "a.checkInAt")
            .optional("checkOutAt", "a.checkOutAt").value("lateMinutes", "a.lateMinutes")
            .value("overtimeMinutes", "a.overtimeMinutes");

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
    public AttendanceResponse checkIn(WorkMode workMode) {
        Long userId = currentActorProvider.current().userId();
        Instant now = Instant.now();
        User user = userRepository.findById(userId).orElseThrow();
        LocalDate today = rules.workDate(user, now);
        Optional<Attendance> recorded = attendanceRepository.findAndLockDay(userId, today);
        if (recorded.isPresent() && recorded.get().getCheckOutAt() == null) {
            throw new ConflictException("You are already checked in");
        }
        if (attendanceRepository.findOpen(userId, now.minus(LONGEST_SHIFT)).isPresent()) {
            throw new ConflictException("Check out of your last shift first");
        }
        if (recorded.isPresent()) {
            return resume(recorded.get(), now);
        }
        Attendance day = rules.newDay(user, today, now, workMode);
        rules.calculate(day);
        attendanceRepository.saveAndFlush(day);
        tell(day);
        log.info("Checked in: userId={}, date={}, workMode={}, lateMinutes={}",
                userId, today, workMode, day.getLateMinutes());
        return AttendanceResponse.from(day);
    }

    private AttendanceResponse resume(Attendance day, Instant now) {
        day.resume(now);
        rules.calculate(day);
        attendanceRepository.saveAndFlush(day);
        tell(day);
        log.info("Checked in after a break: userId={}, date={}, breakMinutes={}",
                day.getUser().getId(), day.getWorkDate(), day.breakTime().toMinutes());
        return AttendanceResponse.from(day);
    }

    @Override
    public AttendanceResponse checkOut() {
        Long userId = currentActorProvider.current().userId();
        Instant now = Instant.now();
        Attendance day = attendanceRepository.findAndLockOpen(userId, now.minus(LONGEST_SHIFT))
                .orElseThrow(() -> new ConflictException("You are not checked in"));
        day.checkOut(now);
        rules.calculate(day);
        attendanceRepository.saveAndFlush(day);
        tell(day);
        log.info("Checked out: userId={}, date={}", userId, day.getWorkDate());
        return AttendanceResponse.from(day);
    }

    @Override
    @Transactional(readOnly = true)
    public AttendanceResponse today() {
        Long userId = currentActorProvider.current().userId();
        Instant now = Instant.now();
        User user = userRepository.findById(userId).orElseThrow();
        // The same day a check-in would get now
        return attendanceRepository.findOpen(userId, now.minus(LONGEST_SHIFT))
                .or(() -> attendanceRepository.findByUserIdAndWorkDate(userId, rules.workDate(user, now)))
                .map(AttendanceResponse::from)
                .orElse(null);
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
        LocalDate employedSince = user.getJoiningDate() != null ? user.getJoiningDate()
                : LocalDate.ofInstant(user.getCreatedAt(), zone);
        List<AttendanceCalendarResponse.Day> days = first.datesUntil(last.plusDays(1)).map(date -> {
            Attendance a = present.get(date);
            List<LeaveSlot> slots = leave.getOrDefault(date, List.of());
            return new AttendanceCalendarResponse.Day(date,
                    statusOf(date, a, slots.size(), holidays.containsKey(date), employedSince), holidays.get(date),
                    dayLeave(slots), a == null ? null : a.getCheckInAt(), a == null ? null : a.getCheckOutAt(),
                    a == null ? null : a.getWorkMode(), a == null ? 0 : a.breakTime().toMinutes(),
                    a == null ? 0 : a.getLateMinutes(),
                    a == null ? 0 : a.getOvertimeMinutes());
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
            return leaveHalves == 1 ? DayStatus.HALF_DAY : DayStatus.PRESENT;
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

    private static List<AttendanceCalendarResponse.DayLeave> dayLeave(List<LeaveSlot> slots) {
        boolean wholeDay = slots.size() == 2 && slots.get(0).getRequest() == slots.get(1).getRequest();
        return slots.stream().limit(wholeDay ? 1 : 2)
                .map(s -> new AttendanceCalendarResponse.DayLeave(s.getRequest().getId(),
                        s.getRequest().getLeaveType().getName(), wholeDay ? null : s.getHalf())).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AttendanceResponse> list(LocalDate from, LocalDate to, Long userId, WorkMode workMode,
            Boolean late, ListQuery query) {
        Actor actor = actorWith(PermissionCode.ATTENDANCE_VIEW);
        LocalDate last = to == null ? LocalDate.now(zone) : to;
        LocalDate first = from == null ? last : from;
        if (first.isAfter(last)) {
            throw new BadRequestException("The from date cannot be after the to date");
        }
        return PageResponse.from(attendanceRepository
                .search(actor.level(), first, last, userId, workMode, late, query.pattern(), query.pageable(SORT))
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

    private void tell(Attendance day) {
        User user = day.getUser();
        livePublisher.publish(LiveEvent.of(LiveResource.ATTENDANCE, day.getId()).toUsers(user.getId())
                .toPermissionAbove(PermissionCode.ATTENDANCE_VIEW, user.getRole().getLevel()));
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }
}
