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
import com.example.project_management_backend.feature.department.entity.Department;
import com.example.project_management_backend.feature.department.repository.DepartmentRepository;
import com.example.project_management_backend.feature.leave.dto.HolidayRequest;
import com.example.project_management_backend.feature.leave.dto.HolidayResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveLimitResponse;
import com.example.project_management_backend.feature.leave.dto.LeaveLimitsRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveTypeRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveTypeResponse;
import com.example.project_management_backend.feature.leave.entity.Holiday;
import com.example.project_management_backend.feature.leave.entity.LeaveLimit;
import com.example.project_management_backend.feature.leave.entity.LeaveSlot;
import com.example.project_management_backend.feature.leave.entity.LeaveType;
import com.example.project_management_backend.feature.leave.repository.HolidayRepository;
import com.example.project_management_backend.feature.leave.repository.LeaveLimitRepository;
import com.example.project_management_backend.feature.leave.repository.LeaveSlotRepository;
import com.example.project_management_backend.feature.leave.repository.LeaveTypeRepository;
import com.example.project_management_backend.feature.leave.service.LeaveDays;
import com.example.project_management_backend.feature.leave.service.LeaveLock;
import com.example.project_management_backend.feature.leave.service.LeaveSettingsService;
import com.example.project_management_backend.feature.leave.service.WorkCalendar;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class LeaveSettingsServiceImpl implements LeaveSettingsService {

    private static final long NONE = -1;
    private static final SortFields TYPE_SORT = new SortFields("createdAt", "t.id")
            .value("createdAt", "t.createdAt").text("name", "t.name").optional("daysPerYear", "t.daysPerYear");
    private static final SortFields HOLIDAY_SORT = new SortFields("date", "h.id")
            .value("date", "h.date").text("name", "h.name");

    private final LeaveTypeRepository typeRepository;
    private final LeaveLimitRepository limitRepository;
    private final HolidayRepository holidayRepository;
    private final LeaveSlotRepository slotRepository;
    private final DepartmentRepository departmentRepository;
    private final WorkCalendar calendar;
    private final AttendanceRules attendanceRules;
    private final LeaveLock leaveLock;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<LeaveTypeResponse> types(Boolean active, ListQuery query) {
        return PageResponse.from(typeRepository.search(active, query.pattern(), query.pageable(TYPE_SORT))
                .map(LeaveTypeResponse::from));
    }

    @Override
    public LeaveTypeResponse createType(LeaveTypeRequest request) {
        Actor actor = policyManager();
        requireValid(request, NONE);
        LeaveType type = typeRepository.saveAndFlush(new LeaveType(request.name(), request.paid(),
                request.daysPerYear(), request.backdateDays(), request.active()));
        tell(LiveResource.LEAVE_TYPE, type.getId());
        log.info("Leave type created: id={}, daysPerYear={}, byUserId={}",
                type.getId(), type.getDaysPerYear(), actor.userId());
        return LeaveTypeResponse.from(type);
    }

    @Override
    public LeaveTypeResponse updateType(Long id, LeaveTypeRequest request) {
        Actor actor = policyManager();
        LeaveType type = typeRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Leave type " + id + " was not found"));
        requireValid(request, id);
        type.update(request.name(), request.paid(), request.daysPerYear(), request.backdateDays(), request.active());
        typeRepository.saveAndFlush(type);
        tell(LiveResource.LEAVE_TYPE, id);
        log.info("Leave type updated: id={}, daysPerYear={}, active={}, byUserId={}",
                id, type.getDaysPerYear(), type.isActive(), actor.userId());
        return LeaveTypeResponse.from(type);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaveLimitResponse> limits(Long departmentId) {
        policyManager();
        findDepartment(departmentId);
        return listLimits(departmentId);
    }

    @Override
    public List<LeaveLimitResponse> replaceLimits(Long departmentId, LeaveLimitsRequest request) {
        Actor actor = policyManager();
        Department department = findDepartment(departmentId);
        leaveLock.acquire();
        Map<Long, LeaveLimit> limits = new LinkedHashMap<>();
        for (LeaveLimitsRequest.Item item : request.limits()) {
            LeaveType type = typeRepository.findById(item.leaveTypeId())
                    .orElseThrow(() -> new NotFoundException("Leave type " + item.leaveTypeId() + " was not found"));
            requireHalfDays(item.daysPerYear());
            LeaveLimit limit = new LeaveLimit(department, type, item.allowed(),
                    item.allowed() ? item.daysPerYear() : null);
            if (limits.put(type.getId(), limit) != null) {
                throw new BadRequestException("Leave type " + type.getId() + " is in the list twice");
            }
        }
        limitRepository.deleteOfDepartment(departmentId);
        limitRepository.saveAllAndFlush(limits.values());
        tell(LiveResource.LEAVE_LIMIT, departmentId);
        log.info("Leave limits changed: departmentId={}, limits={}, byUserId={}", departmentId,
                limits.values().stream().map(l -> l.getLeaveType().getId() + ":"
                        + (!l.isAllowed() ? "not allowed" : l.getDaysPerYear() == null ? "unlimited"
                                : l.getDaysPerYear())).toList(), actor.userId());
        return listLimits(departmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<HolidayResponse> holidays(Integer year, ListQuery query) {
        int wanted = year == null ? calendar.today().getYear() : year;
        return PageResponse.from(holidayRepository
                .search(LocalDate.of(wanted, 1, 1), LocalDate.of(wanted, 12, 31), query.pattern(),
                        query.pageable(HOLIDAY_SORT))
                .map(HolidayResponse::from));
    }

    @Override
    public HolidayResponse addHoliday(HolidayRequest request) {
        Actor actor = policyManager();
        if (request.date().getYear() < 2000 || request.date().getYear() > 2100) {
            throw new BadRequestException("The year must be between 2000 and 2100");
        }
        leaveLock.acquire();
        if (holidayRepository.existsByDate(request.date())) {
            throw new ConflictException("There is already a holiday on " + request.date());
        }
        Holiday holiday = holidayRepository.saveAndFlush(new Holiday(request.date(), request.name()));
        List<LeaveSlot> slots = slotRepository.findByDate(request.date());
        slots.forEach(s -> s.getRequest().removeDays(LeaveDays.HALF));
        slotRepository.deleteAll(slots);
        attendanceRules.recalculateHoliday(request.date());
        tell(LiveResource.HOLIDAY, holiday.getId());
        log.info("Holiday added: date={}, half days of leave given back={}, byUserId={}",
                request.date(), slots.size(), actor.userId());
        return HolidayResponse.from(holiday);
    }

    @Override
    public void deleteHoliday(Long id) {
        Actor actor = policyManager();
        leaveLock.acquire();
        Holiday holiday = holidayRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Holiday " + id + " was not found"));
        holidayRepository.delete(holiday);
        attendanceRules.recalculateHoliday(holiday.getDate());
        tell(LiveResource.HOLIDAY, id);
        log.info("Holiday deleted: date={}, byUserId={}", holiday.getDate(), actor.userId());
    }

    private List<LeaveLimitResponse> listLimits(Long departmentId) {
        Map<Long, LeaveLimit> limits = limitRepository.findByDepartmentId(departmentId).stream()
                .collect(Collectors.toMap(l -> l.getLeaveType().getId(), Function.identity()));
        return typeRepository.findByActiveTrueOrderByIdAsc().stream()
                .map(t -> LeaveLimitResponse.from(t, limits.get(t.getId()))).toList();
    }

    private void tell(LiveResource resource, Long id) {
        livePublisher.publish(LiveEvent.of(resource, id).toEveryone());
    }

    private Actor policyManager() {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.LEAVE_POLICY_MANAGE);
        return actor;
    }

    private Department findDepartment(Long id) {
        return departmentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Department " + id + " was not found"));
    }

    private void requireValid(LeaveTypeRequest request, long exceptId) {
        requireHalfDays(request.daysPerYear());
        if (typeRepository.existsByNameIgnoreCaseAndIdNot(request.name(), exceptId)) {
            throw new ConflictException("Leave type '" + request.name() + "' already exists");
        }
    }

    private static void requireHalfDays(BigDecimal days) {
        if (!LeaveDays.isHalfStep(days)) {
            throw new BadRequestException("Days must be whole or half, such as 12 or 7.5");
        }
    }
}
