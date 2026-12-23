package com.example.project_management_backend.feature.department.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.department.dto.DepartmentRequest;
import com.example.project_management_backend.feature.department.dto.DepartmentResponse;
import com.example.project_management_backend.feature.department.entity.Department;
import com.example.project_management_backend.feature.department.repository.DepartmentRepository;
import com.example.project_management_backend.feature.department.service.DepartmentService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class DepartmentServiceImpl implements DepartmentService {

    private static final long NONE = -1;
    private static final SortFields SORT = new SortFields("name", "d.id")
            .text("name", "d.name").value("createdAt", "d.createdAt");

    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    public DepartmentResponse create(DepartmentRequest request) {
        Actor actor = manager();
        requireFreeName(request.name(), NONE);
        Department department = departmentRepository.saveAndFlush(new Department(request.name()));
        tell(department.getId());
        log.info("Department created: id={}, byUserId={}", department.getId(), actor.userId());
        return DepartmentResponse.from(department);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DepartmentResponse> list(Boolean active, ListQuery query) {
        return PageResponse.from(departmentRepository.search(active, query.pattern(), query.pageable(SORT))
                .map(DepartmentResponse::from));
    }

    @Override
    public DepartmentResponse rename(Long id, DepartmentRequest request) {
        Actor actor = manager();
        Department department = find(id);
        requireFreeName(request.name(), id);
        department.rename(request.name());
        departmentRepository.saveAndFlush(department);
        tell(id);
        log.info("Department renamed: id={}, byUserId={}", id, actor.userId());
        return DepartmentResponse.from(department);
    }

    @Override
    public DepartmentResponse changeStatus(Long id, boolean active) {
        Actor actor = manager();
        Department department = find(id);
        if (!active && userRepository.existsByDepartmentId(id)) {
            throw new ConflictException("Move the users of this department to another one before deactivating it");
        }
        department.setActive(active);
        departmentRepository.saveAndFlush(department);
        tell(id);
        log.info("Department status changed: id={}, active={}, byUserId={}", id, active, actor.userId());
        return DepartmentResponse.from(department);
    }

    private void tell(Long id) {
        livePublisher.publish(LiveEvent.of(LiveResource.DEPARTMENT, id).toEveryone());
    }

    private Actor manager() {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.DEPARTMENT_MANAGE);
        return actor;
    }

    private Department find(Long id) {
        return departmentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Department " + id + " was not found"));
    }

    private void requireFreeName(String name, long exceptId) {
        if (departmentRepository.existsByNameIgnoreCaseAndIdNot(name, exceptId)) {
            throw new ConflictException("Department name '" + name + "' already exists");
        }
    }
}
