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
import com.example.project_management_backend.feature.attendance.dto.CorrectionRequest;
import com.example.project_management_backend.feature.attendance.dto.CorrectionResponse;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.entity.AttendanceCorrection;
import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.CorrectionStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.attendance.repository.AttendanceCorrectionRepository;
import com.example.project_management_backend.feature.attendance.repository.AttendanceRepository;
import com.example.project_management_backend.feature.attendance.service.AttendanceAccess;
import com.example.project_management_backend.feature.attendance.service.AttendanceCorrectionService;
import com.example.project_management_backend.feature.attendance.service.AttendanceRules;
import com.example.project_management_backend.feature.leave.service.WorkCalendar;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional
public class AttendanceCorrectionServiceImpl implements AttendanceCorrectionService {

    private static final SortFields SORT = sortFields();
    private static final SortFields TEAM_SORT = sortFields().text("user", "u.fullName");

    private final AttendanceCorrectionRepository correctionRepository;
    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final AttendanceRules rules;
    private final AttendanceAccess access;
    private final WorkCalendar calendar;
    private final NotificationService notificationService;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;
    private final int daysBack;

    public AttendanceCorrectionServiceImpl(AttendanceCorrectionRepository correctionRepository,
            AttendanceRepository attendanceRepository, UserRepository userRepository, AttendanceRules rules,
            AttendanceAccess access, WorkCalendar calendar, NotificationService notificationService,
            CurrentActorProvider currentActorProvider, LiveEventPublisher livePublisher,
            @Value("${app.attendance.correction-days}") int daysBack) {
        this.correctionRepository = correctionRepository;
        this.attendanceRepository = attendanceRepository;
        this.userRepository = userRepository;
        this.rules = rules;
        this.access = access;
        this.calendar = calendar;
        this.notificationService = notificationService;
        this.currentActorProvider = currentActorProvider;
        this.livePublisher = livePublisher;
        this.daysBack = daysBack;
    }

    @Override
    public CorrectionResponse request(CorrectionRequest request) {
        User user = userRepository.findWithRoleById(currentActorProvider.current().userId()).orElseThrow();
        LocalDate today = calendar.today();
        if (request.date().isAfter(today) || request.date().isBefore(today.minusDays(daysBack))) {
            throw new BadRequestException("The date must be within the last " + daysBack + " days");
        }
        Attendance recorded = attendanceRepository.findByUserIdAndWorkDate(user.getId(), request.date())
                .orElse(null);
        AttendanceCorrection correction = plan(user, request, recorded);
        if (correctionRepository.existsByUserIdAndWorkDateAndStatus(user.getId(), request.date(),
                CorrectionStatus.PENDING)) {
            throw new ConflictException("You have already asked for a correction of this day");
        }
        boolean automatic = access.isHighest(user);
        if (automatic) {
            correction.decide(CorrectionStatus.APPROVED, null, "Approved automatically: nobody is above this user");
        }
        correctionRepository.saveAndFlush(correction);
        if (automatic) {
            apply(correction, user);
        } else {
            List<User> approvers = access.approversOf(user);
            if (approvers.isEmpty()) {
                log.warn("Nobody can decide on the correction: id={}, userId={}", correction.getId(), user.getId());
            }
            notificationService.correctionChanged(user, correction, NotificationType.CORRECTION_REQUESTED, approvers);
        }
        tell(correction);
        log.info("Attendance correction requested: id={}, userId={}, date={}, status={}",
                correction.getId(), user.getId(), request.date(), correction.getStatus());
        return CorrectionResponse.from(correction);
    }

    private AttendanceCorrection plan(User user, CorrectionRequest request, Attendance recorded) {
        Instant in = request.checkInAt() != null || recorded == null ? request.checkInAt() : recorded.getCheckInAt();
        Instant out = request.checkOutAt() != null || recorded == null ? request.checkOutAt()
                : recorded.getCheckOutAt();
        WorkMode mode = request.workMode() != null ? request.workMode()
                : recorded == null ? WorkMode.OFFICE : recorded.getWorkMode();
        if (in == null) {
            throw new BadRequestException("Send checkInAt: there is no check-in on this day");
        }
        if (out == null && request.date().isBefore(calendar.today())) {
            throw new BadRequestException("Send checkOutAt: there is no check-out on this day");
        }
        rules.requireValidTimes(recorded != null ? recorded : rules.newDay(user, request.date(), in, mode), in, out);
        List<WorkBreak> breaks = AttendanceRules.breaks(request.breaks(),
                recorded == null ? List.of() : recorded.getBreaks(), in, out);
        if (recorded != null && in.equals(recorded.getCheckInAt()) && Objects.equals(out, recorded.getCheckOutAt())
                && breaks.equals(recorded.getBreaks()) && mode == recorded.getWorkMode()) {
            throw new BadRequestException("This is what is already recorded");
        }
        return new AttendanceCorrection(user, request.date(), in, out, breaks, mode, recorded,
                request.reason().trim());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CorrectionResponse> mine(CorrectionStatus status, ListQuery query) {
        return PageResponse.from(correctionRepository.findMine(currentActorProvider.current().userId(), status,
                query.pattern(), query.pageable(SORT)).map(CorrectionResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CorrectionResponse> team(CorrectionStatus status, Long userId, ListQuery query) {
        Actor actor = approver();
        return PageResponse.from(correctionRepository.findTeam(actor.level(), AttendanceAccess.decidesOnAll(actor),
                actor.userId(), status, userId, query.pattern(), query.pageable(TEAM_SORT))
                .map(CorrectionResponse::from));
    }

    @Override
    public CorrectionResponse approve(Long id, String note) {
        return decide(id, CorrectionStatus.APPROVED, note, NotificationType.CORRECTION_APPROVED);
    }

    @Override
    public CorrectionResponse reject(Long id, String note) {
        return decide(id, CorrectionStatus.REJECTED, note, NotificationType.CORRECTION_REJECTED);
    }

    private CorrectionResponse decide(Long id, CorrectionStatus status, String note, NotificationType type) {
        Actor actor = approver();
        AttendanceCorrection correction = findPending(id, c -> access.mayDecide(actor, c.getUser()));
        User decider = userRepository.findById(actor.userId()).orElseThrow();
        correction.decide(status, decider, note == null || note.isBlank() ? null : note.trim());
        correctionRepository.saveAndFlush(correction);
        if (status == CorrectionStatus.APPROVED) {
            apply(correction, decider);
        }
        tell(correction);
        notificationService.correctionChanged(decider, correction, type, List.of(correction.getUser()));
        log.info("Attendance correction decided: id={}, userId={}, status={}, byUserId={}",
                id, correction.getUser().getId(), status, actor.userId());
        return CorrectionResponse.from(correction);
    }

    @Override
    public CorrectionResponse cancel(Long id) {
        Long userId = currentActorProvider.current().userId();
        AttendanceCorrection correction = findPending(id, c -> c.getUser().getId().equals(userId));
        correction.decide(CorrectionStatus.CANCELLED, null, null);
        correctionRepository.saveAndFlush(correction);
        tell(correction);
        log.info("Attendance correction cancelled: id={}, userId={}", id, userId);
        return CorrectionResponse.from(correction);
    }

    private void apply(AttendanceCorrection c, User decider) {
        Attendance day = attendanceRepository.findAndLockDay(c.getUser().getId(), c.getWorkDate())
                .orElseGet(() -> rules.newDay(c.getUser(), c.getWorkDate(), c.getCheckInAt(), c.getWorkMode()));
        // The user may have checked out or come back from a break after asking
        List<WorkBreak> breaks = new ArrayList<>(c.getBreaks());
        List<WorkBreak> later = day.getBreaks().stream().filter(b -> b.endAt().isAfter(c.getCreatedAt())).toList();
        Instant out = c.getCheckOutAt();
        if (!later.isEmpty()) {
            breaks.addAll(later);
            if (out != null) {
                breaks.set(c.getBreaks().size(), new WorkBreak(out, later.get(0).endAt()));
            }
            out = day.getCheckOutAt();
        } else if (out == null && day.getCheckOutAt() != null && day.getCheckOutAt().isAfter(c.getCheckInAt())) {
            out = day.getCheckOutAt();
        }
        day.correct(c.getCheckInAt(), out, AttendanceRules.inside(breaks, c.getCheckInAt(), out), decider);
        day.setWorkMode(c.getWorkMode());
        rules.calculate(day);
        attendanceRepository.saveAndFlush(day);
        livePublisher.publish(LiveEvent.of(LiveResource.ATTENDANCE, day.getId()).toUsers(c.getUser().getId())
                .toPermissionAbove(PermissionCode.ATTENDANCE_VIEW, c.getUser().getRole().getLevel()));
    }

    private Actor approver() {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.ATTENDANCE_APPROVE);
        return actor;
    }

    private AttendanceCorrection findPending(Long id, Predicate<AttendanceCorrection> allowed) {
        AttendanceCorrection correction = correctionRepository.findAndLock(id)
                .orElseThrow(() -> new NotFoundException("Correction " + id + " was not found"));
        if (!allowed.test(correction)) {
            throw new AccessDeniedException("You cannot decide on this correction");
        }
        if (correction.getStatus() != CorrectionStatus.PENDING) {
            throw new ConflictException("This correction is already " + correction.getStatus());
        }
        return correction;
    }

    private void tell(AttendanceCorrection correction) {
        User user = correction.getUser();
        livePublisher.publish(LiveEvent.of(LiveResource.ATTENDANCE_CORRECTION, correction.getId())
                .toUsers(user.getId(), user.getManager() == null ? null : user.getManager().getId())
                .toPermissionAbove(PermissionCode.ATTENDANCE_MANAGE, user.getRole().getLevel()));
    }

    private static SortFields sortFields() {
        return new SortFields("createdAt,desc", "c.id").value("createdAt", "c.createdAt").value("date", "c.workDate")
                .constant("status", "c.status", CorrectionStatus.values());
    }
}
