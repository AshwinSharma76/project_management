package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.entity.Shift;
import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.attendance.repository.AttendanceRepository;
import com.example.project_management_backend.feature.attendance.repository.ShiftRepository;
import com.example.project_management_backend.feature.leave.entity.LeaveSlot;
import com.example.project_management_backend.feature.leave.enums.HalfDay;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import com.example.project_management_backend.feature.leave.repository.LeaveSlotRepository;
import com.example.project_management_backend.feature.leave.service.WorkCalendar;
import com.example.project_management_backend.feature.user.entity.User;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Which day a check-in belongs to, and how check-in, check-out and breaks become late minutes and overtime. */
@Component
public class AttendanceRules {

    /** How long before a shift at midnight a check-in already belongs to it. */
    private static final Duration EARLIEST = Duration.ofHours(4);

    /** How long after a check-out the work can still go on when it is past midnight. */
    private static final Duration LONGEST_NIGHT_BREAK = Duration.ofHours(4);

    private final ShiftRepository shiftRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveSlotRepository leaveSlotRepository;
    private final WorkCalendar calendar;
    private final ZoneId zone;
    private final Duration leastOvertime;

    public AttendanceRules(ShiftRepository shiftRepository, AttendanceRepository attendanceRepository,
            LeaveSlotRepository leaveSlotRepository, WorkCalendar calendar, @Value("${app.time-zone}") ZoneId zone,
            @Value("${app.attendance.least-overtime}") Duration leastOvertime) {
        this.shiftRepository = shiftRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveSlotRepository = leaveSlotRepository;
        this.calendar = calendar;
        this.zone = zone;
        this.leastOvertime = leastOvertime;
    }

    /**
     * The day a check-in belongs to: in a night shift the day before until that shift has ended, also the day before
     * when the user comes back from a break after midnight, and shortly before a shift at midnight the next day.
     */
    public LocalDate workDate(User user, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, zone);
        LocalDate yesterday = today.minusDays(1);
        Optional<Shift> shift = shiftOf(user);
        LocalDate tomorrow = today.plusDays(1);
        if (shift.filter(s -> !now.isBefore(s.endAt(today, zone))
                && !now.isBefore(s.startAt(tomorrow, zone).minus(EARLIEST))).isPresent()) {
            return tomorrow;
        }
        if (shift.filter(Shift::endsNextDay).filter(s -> now.isBefore(s.endAt(yesterday, zone))).isPresent()) {
            return yesterday;
        }
        boolean longBeforeShift = shift.filter(s -> now.isBefore(s.startAt(today, zone).minus(EARLIEST))).isPresent();
        return longBeforeShift && !attendanceRepository.existsByUserIdAndWorkDate(user.getId(), today)
                && attendanceRepository.existsByUserIdAndWorkDateAndCheckOutAtAfter(user.getId(), yesterday,
                        now.minus(LONGEST_NIGHT_BREAK)) ? yesterday : today;
    }

    /** Not saved yet. Keeps a copy of the shift as it is now. */
    public Attendance newDay(User user, LocalDate date, Instant checkInAt, WorkMode workMode) {
        Attendance day = new Attendance(user, date, checkInAt);
        day.setWorkMode(workMode);
        shiftOf(user).ifPresent(s -> day.plan(s.getName(), s.startAt(date, zone), s.endAt(date, zone),
                s.getGraceMinutes(), s.getBreakMinutes()));
        day.setDayOff(isDayOff(date));
        return day;
    }

    private boolean isDayOff(LocalDate date) {
        return calendar.isWeekend(date) || !calendar.holidays(date, date).isEmpty();
    }

    /**
     * Call it after every change of the times. Half a day of leave halves the shift and its planned break. The planned
     * break is no work, also for somebody who does not check out for it.
     */
    public void calculate(Attendance day) {
        if (day.getShiftStartAt() == null) {
            return; // recorded before there were shifts
        }
        Set<HalfDay> leave = leaveSlotRepository
                .findByUserIdAndDateBetweenOrderByDateAscHalfAsc(day.getUser().getId(), day.getWorkDate(),
                        day.getWorkDate()).stream()
                .filter(s -> s.getRequest().getStatus() == LeaveStatus.APPROVED)
                .map(LeaveSlot::getHalf).collect(Collectors.toSet());
        Instant start = day.getShiftStartAt();
        Instant end = day.getShiftEndAt();
        Instant middle = start.plus(Duration.between(start, end).dividedBy(2));
        if (leave.contains(HalfDay.FIRST_HALF)) {
            start = middle;
        }
        if (leave.contains(HalfDay.SECOND_HALF)) {
            end = middle;
        }
        boolean off = day.isDayOff() || !start.isBefore(end);
        long late = off ? 0 : Duration.between(start, day.getCheckInAt()).toMinutes();
        Duration plannedBreak = off ? Duration.ZERO
                : Duration.ofMinutes(day.getPlannedBreakMinutes()).dividedBy(leave.isEmpty() ? 1 : 2);
        Duration plannedWork = off ? Duration.ZERO : Duration.between(start, end).minus(plannedBreak);
        Duration away = day.breakTime().compareTo(plannedBreak) > 0 ? day.breakTime() : plannedBreak;
        Duration overtime = day.getCheckOutAt() == null ? Duration.ZERO
                : Duration.between(day.getCheckInAt(), day.getCheckOutAt()).minus(away).minus(plannedWork);
        day.setResult(late > day.getGraceMinutes() ? (int) late : 0,
                overtime.compareTo(leastOvertime) < 0 ? 0 : (int) overtime.toMinutes());
    }

    /** After a holiday was added or deleted: the day may already be recorded. */
    public void recalculateHoliday(LocalDate date) {
        boolean dayOff = isDayOff(date);
        for (Attendance day : attendanceRepository.findByWorkDate(date)) {
            day.setDayOff(dayOff);
            calculate(day);
        }
    }

    /** After approved leave has changed: the days may already be recorded. */
    public void recalculate(Long userId, LocalDate from, LocalDate to) {
        attendanceRepository.findByUserIdAndWorkDateBetweenOrderByWorkDateAsc(userId, from, to)
                .forEach(this::calculate);
    }

    /** @param checkOutAt may be null */
    public void requireValidTimes(Attendance day, Instant checkInAt, Instant checkOutAt) {
        Instant now = Instant.now();
        if (checkInAt.isAfter(now) || (checkOutAt != null && checkOutAt.isAfter(now))) {
            throw new BadRequestException("Times cannot be in the future");
        }
        // Compared as instants: converting an extreme value to a date would fail
        Instant first = day.getWorkDate().atStartOfDay(zone).toInstant();
        Instant last = day.getWorkDate().plusDays(1).atStartOfDay(zone).toInstant();
        if (day.getShiftEndAt() != null && day.getShiftEndAt().isAfter(last)) {
            last = day.getShiftEndAt();
        }
        if (day.getShiftStartAt() != null && day.getShiftStartAt().minus(EARLIEST).isBefore(first)) {
            first = day.getShiftStartAt().minus(EARLIEST);
        }
        if (checkInAt.isBefore(first) || !checkInAt.isBefore(last)) {
            throw new BadRequestException("The check-in must be on " + day.getWorkDate());
        }
        if (checkOutAt != null && (!checkOutAt.isAfter(checkInAt)
                || Duration.between(checkInAt, checkOutAt).compareTo(Duration.ofHours(24)) > 0)) {
            throw new BadRequestException("The check-out must be after the check-in and within 24 hours of it");
        }
    }

    /**
     * The breaks after a correction of the times.
     *
     * @param wanted null to keep the recorded ones that are still between check-in and check-out
     * @param checkOutAt may be null
     */
    public static List<WorkBreak> breaks(List<WorkBreak> wanted, List<WorkBreak> recorded, Instant checkInAt,
            Instant checkOutAt) {
        if (wanted == null) {
            return inside(recorded, checkInAt, checkOutAt);
        }
        List<WorkBreak> sorted = wanted.stream().sorted(Comparator.comparing(WorkBreak::startAt)).toList();
        Instant free = checkInAt;
        for (WorkBreak b : sorted) {
            if (!b.startAt().isAfter(free) || !b.endAt().isAfter(b.startAt()) || b.endAt().isAfter(Instant.now())
                    || checkOutAt != null && !b.endAt().isBefore(checkOutAt)) {
                throw new BadRequestException("Every break must start before it ends, be between check-in and "
                        + "check-out, and not touch another break");
            }
            free = b.endAt();
        }
        return sorted;
    }

    public static List<WorkBreak> inside(List<WorkBreak> breaks, Instant checkInAt, Instant checkOutAt) {
        return breaks.stream().filter(b -> b.startAt().isAfter(checkInAt)
                && (checkOutAt == null || b.endAt().isBefore(checkOutAt))).toList();
    }

    private Optional<Shift> shiftOf(User user) {
        return user.getShift() != null ? Optional.of(user.getShift()) : shiftRepository.findByDefaultShiftTrue();
    }
}
