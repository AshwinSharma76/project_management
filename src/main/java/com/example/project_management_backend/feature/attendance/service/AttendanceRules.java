package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.entity.Shift;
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
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Turns a check-in and a check-out into late minutes and overtime. */
@Component
public class AttendanceRules {

    /** How long before a shift at midnight a check-in already belongs to it. */
    private static final Duration EARLIEST = Duration.ofHours(4);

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
     * The day a check-in belongs to: in a night shift the day before until that shift has ended, and shortly before a
     * shift at midnight the next day.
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
        boolean stillYesterday = shift.filter(Shift::endsNextDay)
                .filter(s -> now.isBefore(s.endAt(yesterday, zone))).isPresent();
        return stillYesterday && !attendanceRepository.existsByUserIdAndWorkDate(user.getId(), yesterday)
                ? yesterday : today;
    }

    /** Not saved yet. Keeps a copy of the shift as it is now. */
    public Attendance newDay(User user, LocalDate date, Instant checkInAt, WorkMode workMode) {
        Attendance day = new Attendance(user, date, checkInAt);
        day.setWorkMode(workMode);
        shiftOf(user).ifPresent(s -> day.plan(s.getName(), s.startAt(date, zone), s.endAt(date, zone),
                s.getGraceMinutes()));
        day.setDayOff(isDayOff(date));
        return day;
    }

    private boolean isDayOff(LocalDate date) {
        return calendar.isWeekend(date) || !calendar.holidays(date, date).isEmpty();
    }

    /** Call it after every change of the times. Half a day of leave halves the shift. */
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
        Duration overtime = day.getCheckOutAt() == null ? Duration.ZERO
                : Duration.between(day.getCheckInAt(), day.getCheckOutAt())
                        .minus(off ? Duration.ZERO : Duration.between(start, end));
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

    private Optional<Shift> shiftOf(User user) {
        return user.getShift() != null ? Optional.of(user.getShift()) : shiftRepository.findByDefaultShiftTrue();
    }
}
