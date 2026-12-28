package com.example.project_management_backend.feature.attendance.service.impl;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.attendance.dto.AttendanceFile;
import com.example.project_management_backend.feature.attendance.dto.AttendanceUploadResponse;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.entity.Shift;
import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.AttendanceCode;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.attendance.repository.AttendanceRepository;
import com.example.project_management_backend.feature.attendance.service.AttendanceRules;
import com.example.project_management_backend.feature.attendance.service.AttendanceSheet;
import com.example.project_management_backend.feature.attendance.service.AttendanceSheet.Day;
import com.example.project_management_backend.feature.attendance.service.AttendanceSheet.UserDays;
import com.example.project_management_backend.feature.attendance.service.AttendanceSheetService;
import com.example.project_management_backend.feature.leave.entity.LeaveSlot;
import com.example.project_management_backend.feature.leave.enums.HalfDay;
import com.example.project_management_backend.feature.leave.repository.LeaveSlotRepository;
import com.example.project_management_backend.feature.leave.service.WorkCalendar;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.io.InputStream;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads everything it needs for the month with a few queries, however many users there are. */
@Slf4j
@Service
@Transactional
public class AttendanceSheetServiceImpl implements AttendanceSheetService {

    private static final YearMonth FIRST_MONTH = YearMonth.of(2000, 1);

    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final LeaveSlotRepository leaveSlotRepository;
    private final WorkCalendar calendar;
    private final AttendanceRules rules;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;
    private final JdbcTemplate jdbc;
    private final ZoneId zone;

    public AttendanceSheetServiceImpl(AttendanceRepository attendanceRepository, UserRepository userRepository,
            LeaveSlotRepository leaveSlotRepository, WorkCalendar calendar, AttendanceRules rules,
            CurrentActorProvider currentActorProvider, LiveEventPublisher livePublisher, JdbcTemplate jdbc,
            @Value("${app.time-zone}") ZoneId zone) {
        this.attendanceRepository = attendanceRepository;
        this.userRepository = userRepository;
        this.leaveSlotRepository = leaveSlotRepository;
        this.calendar = calendar;
        this.rules = rules;
        this.currentActorProvider = currentActorProvider;
        this.livePublisher = livePublisher;
        this.jdbc = jdbc;
        this.zone = zone;
    }

    private record UserDate(Long userId, LocalDate date) {
    }

    /** What is known about the days of a month before the sheet. */
    private record Known(Map<UserDate, Attendance> recorded, Map<UserDate, Set<HalfDay>> leave,
            Set<LocalDate> holidays) {

        private Set<HalfDay> leaveOn(UserDate key) {
            return leave.getOrDefault(key, Set.of());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AttendanceFile template(YearMonth month, Long departmentId) {
        Actor actor = manager();
        YearMonth wanted = month == null ? YearMonth.now(zone) : month;
        requireUsable(wanted);
        List<User> users = userRepository.findActiveBelow(actor.level(), departmentId);
        List<Long> ids = users.stream().map(User::getId).toList();
        Known known = known(wanted, ids, attendanceRepository.findByUserIdInAndWorkDateBetween(
                ids, wanted.atDay(1), wanted.atEndOfMonth()));
        List<UserDays> rows = users.stream().map(user -> new UserDays(user.getId(), user.getFullName().strip(),
                wanted.atDay(1).datesUntil(wanted.atEndOfMonth().plusDays(1))
                        .map(date -> isBeforeJoining(user, date) ? Day.EMPTY : current(user, date, known)).toList()))
                .toList();
        byte[] content = AttendanceSheet.write(wanted, rows, day -> isDayOff(wanted.atDay(day), known));
        log.info("Attendance template downloaded: month={}, users={}, byUserId={}",
                wanted, users.size(), actor.userId());
        return new AttendanceFile("attendance-" + wanted + ".xlsx", content);
    }

    @Override
    public AttendanceUploadResponse upload(InputStream file) {
        Actor actor = manager();
        AttendanceSheet.Content sheet = AttendanceSheet.read(file);
        YearMonth month = sheet.month();
        requireUsable(month);
        // Two uploads at the same moment would add the same days
        jdbc.query("select pg_advisory_xact_lock(hashtextextended('attendance-sheet', 0))", rs -> { });
        List<Long> ids = sheet.users().stream().map(UserDays::userId).toList();
        Map<Long, User> users = userRepository.findWithShiftByIdIn(ids).stream()
                .filter(u -> u.getRole().getLevel() > actor.level())
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Known known = known(month, users.keySet(), attendanceRepository.findAndLockDays(
                users.keySet(), month.atDay(1), month.atEndOfMonth()));
        User editor = userRepository.findById(actor.userId()).orElseThrow();
        Shift defaultShift = rules.defaultShift();
        List<Attendance> added = new ArrayList<>();
        Set<Long> changed = new HashSet<>();
        int days = 0;
        int lowest = 0;
        for (UserDays row : sheet.users()) {
            User user = users.get(row.userId());
            if (user == null) {
                sheet.mistakes().add(row.nameCell(),
                        "User " + row.userId() + " was not found or is not below your own level");
                continue;
            }
            if (!user.getFullName().strip().equals(row.name())) {
                sheet.mistakes().add(row.nameCell(), "The name of user " + row.userId()
                        + " is different in the system. The name cannot be changed here.");
                continue;
            }
            for (int day = 1; day <= row.days().size(); day++) {
                LocalDate date = month.atDay(day);
                Day wanted = row.days().get(day - 1);
                Attendance recorded = known.recorded().get(new UserDate(user.getId(), date));
                if (wanted.isEmpty() || isKnown(wanted, current(user, date, known), recorded)) {
                    continue;
                }
                Attendance entry = recorded != null ? recorded
                        : rules.newDay(user, date, null, WorkMode.OFFICE, AttendanceRules.shiftOf(user, defaultShift), isDayOff(date, known));
                if (!write(entry, wanted, row, day, sheet.mistakes())) {
                    continue;
                }
                entry.setCorrectedBy(editor);
                rules.calculate(entry, known.leaveOn(new UserDate(user.getId(), date)));
                if (recorded == null) {
                    added.add(entry);
                }
                changed.add(user.getId());
                lowest = Math.max(lowest, user.getRole().getLevel());
                days++;
            }
        }
        sheet.mistakes().throwIfAny();
        attendanceRepository.flush();
        insert(added);
        if (days > 0) {
            livePublisher.publish(LiveEvent.of(LiveResource.ATTENDANCE, null).toUsers(changed.toArray(Long[]::new))
                    .toPermissionAbove(PermissionCode.ATTENDANCE_VIEW, lowest));
        }
        log.info("Attendance uploaded: month={}, users={}, usersChanged={}, daysChanged={}, byUserId={}",
                month, sheet.users().size(), changed.size(), days, actor.userId());
        return new AttendanceUploadResponse(month.toString(), sheet.users().size(), changed.size(), days);
    }

    /** @return false when the cells are wrong; then the reason is in the mistakes */
    private boolean write(Attendance entry, Day wanted, UserDays row, int day, AttendanceSheet.Mistakes mistakes) {
        String status = row.cell(AttendanceSheet.STATUS, day);
        boolean hasTimes = wanted.checkIn() != null || wanted.checkOut() != null;
        LocalDate date = entry.getWorkDate();
        LocalDate today = calendar.today();
        if (wanted.code() == null) {
            mistakes.add(status, "Write a status next to the time");
        } else if (isBeforeJoining(entry.getUser(), date)) {
            mistakes.add(status, "This is before the joining date " + entry.getUser().getJoiningDate());
        } else if (date.isAfter(today) && (wanted.code().getStatus().isWorked() || wanted.code() == AttendanceCode.A)) {
            mistakes.add(status, "A future day can only be L or H");
        } else if (!wanted.code().getStatus().isWorked()) {
            if (hasTimes) {
                mistakes.add(status, wanted.code().getText() + " has no times. Delete the times or change the status.");
                return false;
            }
            entry.mark(wanted.code().getStatus());
            return true;
        } else {
            return writeTimes(entry, wanted, row, day, mistakes);
        }
        return false;
    }

    private boolean writeTimes(Attendance entry, Day wanted, UserDays row, int day,
            AttendanceSheet.Mistakes mistakes) {
        String line = AttendanceSheet.CHECK_IN;
        try {
            // A recorded time has seconds. It stays as it is when the minutes in the sheet are the same.
            Instant in = isSame(entry.getCheckInAt(), wanted.checkIn()) ? entry.getCheckInAt()
                    : rules.checkInAt(entry, wanted.checkIn());
            Instant out = entry.getCheckOutAt();
            if (!isSame(out, wanted.checkOut())) {
                line = AttendanceSheet.CHECK_OUT;
                if (in == null) {
                    throw new BadRequestException("A check-out needs a check-in");
                }
                out = rules.checkOutAt(in, wanted.checkOut());
            }
            rules.requireValidTimes(entry, in, out);
            List<WorkBreak> breaks = AttendanceRules.inside(entry.getBreaks(), in, out);
            entry.correct(in, out, breaks, null);
            entry.mark(wanted.code().getStatus());
            entry.setWorkMode(wanted.code().getWorkMode());
            AttendanceRules.addHalfDayRule(entry);
            return true;
        } catch (BadRequestException e) {
            mistakes.add(row.cell(line, day), e.getMessage());
            return false;
        }
    }

    private void insert(List<Attendance> days) {
        jdbc.batchUpdate("insert into attendance (user_id, work_date, check_in_at, check_out_at, mark, status, "
                + "work_mode, shift_name, shift_start_at, shift_end_at, half_day_before_at, grace_minutes, "
                + "planned_break_minutes, day_off, late_minutes, overtime_minutes, corrected_by) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", days, 1000, (statement, d) -> {
                    Object[] values = {d.getUser().getId(), java.sql.Date.valueOf(d.getWorkDate()),
                        time(d.getCheckInAt()), time(d.getCheckOutAt()),
                        d.getMark() == null ? null : d.getMark().name(), d.getStatus().name(),
                        d.getWorkMode().name(), d.getShiftName(), time(d.getShiftStartAt()), time(d.getShiftEndAt()),
                        time(d.getHalfDayBeforeAt()), d.getGraceMinutes(), d.getPlannedBreakMinutes(), d.isDayOff(),
                        d.getLateMinutes(), d.getOvertimeMinutes(), d.getCorrectedBy().getId()};
                    for (int i = 0; i < values.length; i++) {
                        statement.setObject(i + 1, values[i]);
                    }
                });
    }

    private static Timestamp time(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private Known known(YearMonth month, Collection<Long> userIds, List<Attendance> recorded) {
        LocalDate first = month.atDay(1);
        LocalDate last = month.atEndOfMonth();
        return new Known(recorded.stream().collect(Collectors.toMap(
                        a -> new UserDate(a.getUser().getId(), a.getWorkDate()), Function.identity())),
                leaveSlotRepository.findApproved(userIds, first, last).stream().collect(Collectors.groupingBy(
                        s -> new UserDate(s.getUserId(), s.getDate()),
                        Collectors.mapping(LeaveSlot::getHalf, Collectors.toSet()))),
                calendar.holidays(first, last).keySet());
    }

    /** What the template shows for a day. */
    private Day current(User user, LocalDate date, Known known) {
        UserDate key = new UserDate(user.getId(), date);
        Attendance entry = known.recorded().get(key);
        if (entry != null) {
            AttendanceCode code = AttendanceCode.of(entry.getStatus(), entry.getWorkMode());
            return entry.isWorked() ? new Day(code, minutes(entry.getCheckInAt()), minutes(entry.getCheckOutAt()))
                    : new Day(code, null, null);
        }
        if (isDayOff(date, known)) {
            return new Day(AttendanceCode.H, null, null);
        }
        return known.leaveOn(key).size() == 2 ? new Day(AttendanceCode.L, null, null) : Day.EMPTY;
    }

    /**
     * Empty times next to a status change nothing, and neither does P where leaving early has made it half a day.
     *
     * @param recorded may be null
     */
    private static boolean isKnown(Day wanted, Day current, Attendance recorded) {
        boolean halfByTimes = recorded != null && recorded.getMark() == null && wanted.code() != null
                && wanted.code().getStatus() == DayStatus.PRESENT
                && wanted.code().getWorkMode() == recorded.getWorkMode();
        return (wanted.code() == current.code() || halfByTimes)
                && (wanted.checkIn() == null || wanted.checkIn().equals(current.checkIn()))
                && (wanted.checkOut() == null || wanted.checkOut().equals(current.checkOut()));
    }

    /** @param wanted null to keep the recorded time */
    private boolean isSame(Instant recorded, LocalTime wanted) {
        return wanted == null || Objects.equals(minutes(recorded), wanted);
    }

    private LocalTime minutes(Instant time) {
        return time == null ? null : LocalTime.ofInstant(time, zone).truncatedTo(ChronoUnit.MINUTES);
    }

    private boolean isDayOff(LocalDate date, Known known) {
        return calendar.isWeekend(date) || known.holidays().contains(date);
    }

    private static boolean isBeforeJoining(User user, LocalDate date) {
        return user.getJoiningDate() != null && date.isBefore(user.getJoiningDate());
    }

    private void requireUsable(YearMonth month) {
        if (month.isBefore(FIRST_MONTH) || month.isAfter(YearMonth.now(zone).plusMonths(12))) {
            throw new BadRequestException("The month must be between " + FIRST_MONTH + " and 12 months from now");
        }
    }

    private Actor manager() {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.ATTENDANCE_MANAGE);
        return actor;
    }
}
