package com.example.project_management_backend.feature.department.dto;

import com.example.project_management_backend.feature.department.entity.Department;

/** The few fields shown inside other objects. */
public record DepartmentSummary(Long id, String name) {

    /** @param department may be null */
    public static DepartmentSummary from(Department department) {
        return department == null ? null : new DepartmentSummary(department.getId(), department.getName());
    }
}
