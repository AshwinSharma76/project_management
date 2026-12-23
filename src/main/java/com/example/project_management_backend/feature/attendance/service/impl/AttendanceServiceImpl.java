package com.example.project_management_backend.feature.attendance.service.impl;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.attendance.dto.AttendanceResponse;
import com.example.project_management_backend.feature.attendance.dto.CorrectAttendanceRequest;
import com.example.project_management_backend.feature.attendance.dto.MonthResponse;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.repository.AttendanceRepository;
import com.example.project_management_backend.feature.attendance.service.AttendanceService;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional
public class AttendanceServiceImpl implements AttendanceService {

    /** Allows a check-out after midnight. An older day without check-out was forgotten and needs a correction. */
    private static final Duration LONGEST_SHIFT = Duration.ofHours(16);

    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final CurrentActorProvider currentActorProvider;
    private final ZoneId zone;

    public AttendanceServiceImpl(AttendanceRepository attendanceRepository, UserRepository userRepository,
            CurrentActorProvider currentActorProvider, @Value("${app.time-zone}") ZoneId zone) {
        this.attendanceRepository = attendanceRepository;
        this.userRepository = userRepository;
        this.currentActorProvider = currentActorProvider;
        this.zone = zone;
    }

    @Override
    public AttendanceResponse checkIn() {
        Long userId = currentActorProvider.current().userId();
        Instant now = Instant.now();
        LocalDate today = LocalDate.ofInstant(now, zone);
        if (attendanceRepository.existsByUserIdAndWorkDate(userId, today)) {
            throw new ConflictException("You have already checked in today");
        }
        if (findOpen(userId, now).isPresent()) {
            throw new ConflictException("Check out of your last shift first");
        }
        Attendance day = attendanceRepository.saveAndFlush(
                new Attendance(userRepository.findById(userId).orElseThrow(), today, now));
        log.info("Checked in: userId={}, date={}", userId, today);
        return AttendanceResponse.from(day);
    }

    @Override
    public AttendanceResponse checkOut() {
        Long userId = currentActorProvider.current().userId();
        Instant now = Instant.now();
        Attendance day = findOpen(userId, now)
                .orElseThrow(() -> new ConflictException("You are not checked in"));
        day.checkOut(now);
        attendanceRepository.saveAndFlush(day);
        log.info("Checked out: userId={}, date={}", userId, day.getWorkDate());
        return AttendanceResponse.from(day);
    }

    @Override
    @Transactional(readOnly = true)
    public AttendanceResponse today() {
        Long userId = currentActorProvider.current().userId();
        Instant now = Instant.now();
        return findOpen(userId, now)
                .or(() -> attendanceRepository.findByUserIdAndWorkDate(userId, LocalDate.ofInstant(now, zone)))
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
    public PageResponse<AttendanceResponse> list(LocalDate from, LocalDate to, Long userId, int page, int size) {
        Actor actor = actorWith(PermissionCode.ATTENDANCE_VIEW);
        LocalDate last = to == null ? LocalDate.now(zone) : to;
        LocalDate first = from == null ? last : from;
        if (first.isAfter(last)) {
            throw new BadRequestException("The from date cannot be after the to date");
        }
        return PageResponse.from(attendanceRepository
                .search(actor.level(), first, last, userId, PageRequest.of(page, size))
                .map(AttendanceResponse::from));
    }

    @Override
    public AttendanceResponse correct(Long id, CorrectAttendanceRequest request) {
        Actor actor = actorWith(PermissionCode.ATTENDANCE_MANAGE);
        Attendance day = attendanceRepository.findAndLock(id)
                .orElseThrow(() -> new NotFoundException("Attendance " + id + " was not found"));
        actor.requireAuthorityOver(day.getUser().getRole().getLevel());
        if (request.checkInAt() == null && request.checkOutAt() == null) {
            throw new BadRequestException("Send checkInAt, checkOutAt or both");
        }
        Instant in = request.checkInAt() == null ? day.getCheckInAt() : request.checkInAt();
        Instant out = request.checkOutAt() == null ? day.getCheckOutAt() : request.checkOutAt();
        requireValidTimes(day.getWorkDate(), in, out);
        day.correct(in, out, userRepository.findById(actor.userId()).orElseThrow());
        attendanceRepository.saveAndFlush(day);
        log.info("Attendance corrected: id={}, checkInAt={}, checkOutAt={}, byUserId={}",
                id, in, out, actor.userId());
        return AttendanceResponse.from(day);
    }

    private void requireValidTimes(LocalDate workDate, Instant in, Instant out) {
        Instant now = Instant.now();
        if (in.isAfter(now) || (out != null && out.isAfter(now))) {
            throw new BadRequestException("Times cannot be in the future");
        }
        // Compared as instants: converting an extreme value to a date would fail
        if (in.isBefore(workDate.atStartOfDay(zone).toInstant())
                || !in.isBefore(workDate.plusDays(1).atStartOfDay(zone).toInstant())) {
            throw new BadRequestException("The check-in must be on " + workDate);
        }
        if (out != null && (!out.isAfter(in) || Duration.between(in, out).compareTo(Duration.ofHours(24)) > 0)) {
            throw new BadRequestException("The check-out must be after the check-in and within 24 hours of it");
        }
    }

    private Optional<Attendance> findOpen(Long userId, Instant now) {
        return attendanceRepository.findFirstByUserIdAndCheckOutAtIsNullAndCheckInAtAfterOrderByIdDesc(
                userId, now.minus(LONGEST_SHIFT));
    }

    private Actor actorWith(String permission) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(permission);
        return actor;
    }
}
