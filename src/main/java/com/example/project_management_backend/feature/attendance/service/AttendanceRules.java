package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.entity.Shift;
import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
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
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** How check-in, check-out and breaks of a day become its status, late minutes and overtime. */
@Component
public class AttendanceRules {

    /** How long before a shift at midnight a check-in already belongs to it. */
    private static final Duration EARLIEST = Duration.ofHours(4);

    /** A later check-out in the sheet is a typing mistake, such as 06:30 instead of 18:30. */
    private static final Duration LONGEST = Duration.ofHours(16);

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

    /** Not saved yet. Keeps a copy of the shift as it is now. */
    public Attendance newDay(User user, LocalDate date, Instant checkInAt, WorkMode workMode) {
        return newDay(user, date, checkInAt, workMode, shiftOf(user, defaultShift()), isDayOff(date));
    }

    /**
     * For many days at once: the caller has already looked up the shift and the day.
     *
     * @param shift may be null
     */
    public Attendance newDay(User user, LocalDate date, Instant checkInAt, WorkMode workMode, Shift shift,
            boolean dayOff) {
        Attendance day = new Attendance(user, date, checkInAt);
        day.setWorkMode(workMode);
        if (shift != null) {
            day.plan(shift.getName(), shift.startAt(date, zone), shift.endAt(date, zone),
                    shift.halfDayBeforeAt(date, zone), shift.getGraceMinutes(), shift.getBreakMinutes());
        }
        day.setDayOff(dayOff);
        return day;
    }

    /** For everybody without a shift of their own; null when there is none. */
    public Shift defaultShift() {
        return shiftRepository.findByDefaultShiftTrue().orElse(null);
    }

    public static Shift shiftOf(User user, Shift defaultShift) {
        return user.getShift() != null ? user.getShift() : defaultShift;
    }

    private boolean isDayOff(LocalDate date) {
        return calendar.isWeekend(date) || !calendar.holidays(date, date).isEmpty();
    }

    /** For a day from before there was this rule, once somebody writes it again. */
    public static void addHalfDayRule(Attendance day) {
        if (day.getHalfDayBeforeAt() == null && day.getShiftStartAt() != null) {
            Instant early = day.getShiftEndAt().minus(Duration.ofHours(2));
            Instant middle = day.getShiftStartAt()
                    .plus(Duration.between(day.getShiftStartAt(), day.getShiftEndAt()).dividedBy(2));
            day.setHalfDayBeforeAt(early.isAfter(middle) ? early : middle);
        }
    }

    /** Call it after every change of a day. */
    public void calculate(Attendance day) {
        calculate(day, approvedLeave(day.getUser().getId(), day.getWorkDate()));
    }

    /**
     * Half a day of leave halves the shift and its planned break. The planned break is no work, also for somebody who
     * does not check out for it.
     *
     * @param leave the halves of this day with approved leave
     */
    public void calculate(Attendance day, Set<HalfDay> leave) {
        DayStatus status = statusOf(day, leave);
        if (!day.isWorked() || day.getShiftStartAt() == null || day.getCheckInAt() == null) {
            day.setResult(status, 0, 0); // also for days recorded before there were shifts
            return;
        }
        Instant start = day.getShiftStartAt();
        Instant end = day.getShiftEndAt();
        Duration half = Duration.between(start, end).dividedBy(2);
        Instant middle = start.plus(half);
        boolean halfAbsent = status == DayStatus.HALF_DAY && leave.isEmpty();
        // Whoever comes closer to the middle than to the start of half a day has worked the second half
        if (leave.contains(HalfDay.FIRST_HALF)
                || halfAbsent && day.getCheckInAt().isAfter(start.plus(half.dividedBy(2)))) {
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
        Duration overtime = day.getCheckOutAt() == null || halfAbsent && !off ? Duration.ZERO
                : Duration.between(day.getCheckInAt(), day.getCheckOutAt()).minus(away).minus(plannedWork);
        day.setResult(status, late > day.getGraceMinutes() ? (int) late : 0,
                overtime.compareTo(leastOvertime) < 0 ? 0 : (int) overtime.toMinutes());
    }

    private static DayStatus statusOf(Attendance day, Set<HalfDay> leave) {
        if (day.getMark() != null) {
            return day.getMark();
        }
        boolean leftEarly = !day.isDayOff() && day.getCheckOutAt() != null && day.getHalfDayBeforeAt() != null
                && day.getCheckOutAt().isBefore(day.getHalfDayBeforeAt());
        return leftEarly || leave.size() == 1 ? DayStatus.HALF_DAY : DayStatus.PRESENT;
    }

    private Set<HalfDay> approvedLeave(Long userId, LocalDate date) {
        return leaveSlotRepository.findByUserIdAndDateBetweenOrderByDateAscHalfAsc(userId, date, date).stream()
                .filter(s -> s.getRequest().getStatus() == LeaveStatus.APPROVED)
                .map(LeaveSlot::getHalf).collect(Collectors.toSet());
    }

    /** After a correction of the times: somebody who was there from morning to evening has not worked half a day. */
    public void clearHalfDay(Attendance day) {
        if (day.getMark() == DayStatus.HALF_DAY && day.getHalfDayBeforeAt() != null && day.getCheckInAt() != null
                && day.getCheckOutAt() != null && !day.getCheckOutAt().isBefore(day.getHalfDayBeforeAt())
                && Duration.between(day.getShiftStartAt(), day.getCheckInAt()).compareTo(
                        Duration.between(day.getShiftStartAt(), day.getShiftEndAt()).dividedBy(4)) <= 0) {
            day.mark(DayStatus.PRESENT);
        }
    }

    /** After a holiday was added or deleted: the day may already be recorded. */
    public void recalculateHoliday(LocalDate date) {
        boolean dayOff = isDayOff(date);
        for (Attendance day : attendanceRepository.findByWorkDate(date)) {
            day.setDayOff(dayOff);
            if (!dayOff || day.isWorked() || !replaceMark(day, DayStatus.HOLIDAY)) {
                calculate(day);
            }
        }
    }

    /** After approved leave has changed: the days may already be recorded. */
    public void recalculate(Long userId, LocalDate from, LocalDate to) {
        for (Attendance day : attendanceRepository
                .findByUserIdAndWorkDateBetweenOrderByWorkDateAsc(userId, from, to)) {
            Set<HalfDay> leave = approvedLeave(userId, day.getWorkDate());
            if (day.getMark() != DayStatus.ABSENT || leave.size() < 2 || !replaceMark(day, DayStatus.LEAVE)) {
                calculate(day, leave);
            }
        }
    }

    /**
     * A newer holiday or leave takes the place of what somebody wrote before.
     *
     * @return whether the entry was deleted, because the calendar already says it all
     */
    private boolean replaceMark(Attendance day, DayStatus status) {
        if (day.getCheckInAt() == null) {
            attendanceRepository.delete(day);
            return true;
        }
        day.mark(status);
        return false;
    }

    /** The moment that a time of day means as check-in: in a night shift it can be after midnight. */
    public Instant checkInAt(Attendance day, LocalTime time) {
        Instant sameDay = day.getWorkDate().atTime(time).atZone(zone).toInstant();
        if (day.getShiftStartAt() == null) {
            return sameDay;
        }
        return Stream.of(-1, 0, 1).map(d -> day.getWorkDate().plusDays(d).atTime(time).atZone(zone).toInstant())
                .filter(t -> !t.isBefore(firstCheckIn(day)) && t.isBefore(lastCheckIn(day)))
                .min(Comparator.comparing(t -> Duration.between(day.getShiftStartAt(), t).abs())).orElse(sameDay);
    }

    /** The first moment with this time of day after the check-in. */
    public Instant checkOutAt(Instant checkInAt, LocalTime time) {
        LocalDate date = LocalDate.ofInstant(checkInAt, zone);
        Instant sameDay = date.atTime(time).atZone(zone).toInstant();
        Instant out = sameDay.isAfter(checkInAt) ? sameDay : date.plusDays(1).atTime(time).atZone(zone).toInstant();
        if (Duration.between(checkInAt, out).compareTo(LONGEST) > 0) {
            throw new BadRequestException("The check-out must be after the check-in and within 16 hours of it");
        }
        return out;
    }

    /** The check-in can be as early as this, normally the start of the day. */
    private Instant firstCheckIn(Attendance day) {
        Instant midnight = day.getWorkDate().atStartOfDay(zone).toInstant();
        Instant early = day.getShiftStartAt() == null ? midnight : day.getShiftStartAt().minus(EARLIEST);
        return early.isBefore(midnight) ? early : midnight;
    }

    /** The check-in must be before this, normally the end of the day. */
    private Instant lastCheckIn(Attendance day) {
        Instant midnight = day.getWorkDate().plusDays(1).atStartOfDay(zone).toInstant();
        return day.getShiftEndAt() != null && day.getShiftEndAt().isAfter(midnight) ? day.getShiftEndAt() : midnight;
    }

    /** Both times may be null, but a check-out needs a check-in. */
    public void requireValidTimes(Attendance day, Instant checkInAt, Instant checkOutAt) {
        if (checkInAt == null) {
            if (checkOutAt != null) {
                throw new BadRequestException("A check-out needs a check-in");
            }
            return;
        }
        Instant now = Instant.now();
        if (checkInAt.isAfter(now) || (checkOutAt != null && checkOutAt.isAfter(now))) {
            throw new BadRequestException("Times cannot be in the future");
        }
        // Compared as instants: converting an extreme value to a date would fail
        if (checkInAt.isBefore(firstCheckIn(day)) || !checkInAt.isBefore(lastCheckIn(day))) {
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
     * @param checkInAt may be null when there are no breaks
     * @param checkOutAt may be null
     */
    public static List<WorkBreak> breaks(List<WorkBreak> wanted, List<WorkBreak> recorded, Instant checkInAt,
            Instant checkOutAt) {
        if (wanted == null) {
            return inside(recorded, checkInAt, checkOutAt);
        }
        if (checkInAt == null && !wanted.isEmpty()) {
            throw new BadRequestException("Breaks need a check-in");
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
        return checkInAt == null ? List.of() : breaks.stream().filter(b -> b.startAt().isAfter(checkInAt)
                && (checkOutAt == null || b.endAt().isBefore(checkOutAt))).toList();
    }
}
