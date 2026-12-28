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
import com.example.project_management_backend.feature.attendance.dto.ShiftRequest;
import com.example.project_management_backend.feature.attendance.dto.ShiftResponse;
import com.example.project_management_backend.feature.attendance.entity.Shift;
import com.example.project_management_backend.feature.attendance.repository.ShiftRepository;
import com.example.project_management_backend.feature.attendance.service.ShiftService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.Duration;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ShiftServiceImpl implements ShiftService {

    private static final long NONE = -1;
    /** Nobody works longer than this in one go. */
    private static final Duration LONGEST = Duration.ofHours(16);
    private static final SortFields SORT = new SortFields("name", "s.id")
            .text("name", "s.name").value("startTime", "s.startTime").value("createdAt", "s.createdAt");

    private final ShiftRepository shiftRepository;
    private final UserRepository userRepository;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ShiftResponse> list(Boolean active, ListQuery query) {
        return PageResponse.from(shiftRepository.search(active, query.pattern(), query.pageable(SORT))
                .map(ShiftResponse::from));
    }

    @Override
    public ShiftResponse create(ShiftRequest request) {
        Actor actor = manager();
        int breakMinutes = Objects.requireNonNullElse(request.breakMinutes(), 0);
        requireValid(request, breakMinutes, NONE);
        Shift shift = new Shift(request.name(), request.startTime(), request.endTime(), request.graceMinutes(),
                breakMinutes);
        setHalfDay(shift, request);
        shiftRepository.saveAndFlush(shift);
        tell(shift.getId());
        log.info("Shift created: id={}, byUserId={}", shift.getId(), actor.userId());
        return ShiftResponse.from(shift);
    }

    @Override
    public ShiftResponse update(Long id, ShiftRequest request) {
        Actor actor = manager();
        Shift shift = find(id);
        int breakMinutes = Objects.requireNonNullElse(request.breakMinutes(), shift.getBreakMinutes());
        requireValid(request, breakMinutes, id);
        shift.update(request.name(), request.startTime(), request.endTime(), request.graceMinutes(), breakMinutes);
        setHalfDay(shift, request);
        shiftRepository.saveAndFlush(shift);
        tell(id);
        log.info("Shift updated: id={}, byUserId={}", id, actor.userId());
        return ShiftResponse.from(shift);
    }

    @Override
    public ShiftResponse changeStatus(Long id, boolean active) {
        Actor actor = manager();
        Shift shift = find(id);
        if (!active && shift.isDefaultShift()) {
            throw new ConflictException("Make another shift the default before deactivating this one");
        }
        if (!active && userRepository.existsByShiftId(id)) {
            throw new ConflictException("Move the users of this shift to another one before deactivating it");
        }
        shift.setActive(active);
        shiftRepository.saveAndFlush(shift);
        tell(id);
        log.info("Shift status changed: id={}, active={}, byUserId={}", id, active, actor.userId());
        return ShiftResponse.from(shift);
    }

    @Override
    public ShiftResponse makeDefault(Long id) {
        Actor actor = manager();
        if (!find(id).isActive()) {
            throw new ConflictException("Shift " + id + " is not active");
        }
        shiftRepository.clearDefault();
        shiftRepository.setDefault(id);
        tell(id);
        log.info("Default shift changed: id={}, byUserId={}", id, actor.userId());
        return ShiftResponse.from(find(id));
    }

    private void tell(Long id) {
        livePublisher.publish(LiveEvent.of(LiveResource.SHIFT, id).toEveryone());
    }

    private Actor manager() {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.ATTENDANCE_MANAGE);
        return actor;
    }

    private Shift find(Long id) {
        return shiftRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Shift " + id + " was not found"));
    }

    private static void setHalfDay(Shift shift, ShiftRequest request) {
        if (request.halfDayBefore() != null) {
            shift.setHalfDayBefore(request.halfDayBefore());
        }
        if (!shift.contains(shift.halfDayBefore())) {
            throw new BadRequestException("halfDayBefore must be after the start and not after the end of the shift");
        }
    }

    private void requireValid(ShiftRequest request, int breakMinutes, long exceptId) {
        Duration length = Duration.between(request.startTime(), request.endTime());
        if (length.isNegative()) {
            length = length.plusDays(1);
        }
        if (length.isZero() || length.compareTo(LONGEST) > 0) {
            throw new BadRequestException("A shift must be longer than 0 and not longer than 16 hours");
        }
        if (breakMinutes >= length.toMinutes()) {
            throw new BadRequestException("The break must be shorter than the shift");
        }
        if (shiftRepository.existsByNameIgnoreCaseAndIdNot(request.name(), exceptId)) {
            throw new ConflictException("Shift '" + request.name() + "' already exists");
        }
    }
}
