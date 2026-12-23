package com.example.project_management_backend.feature.department.dto;

import com.example.project_management_backend.feature.department.entity.Department;
import java.time.Instant;

public record DepartmentResponse(Long id, String name, boolean active, Instant createdAt, Instant updatedAt) {

    public static DepartmentResponse from(Department d) {
        return new DepartmentResponse(d.getId(), d.getName(), d.isActive(), d.getCreatedAt(), d.getUpdatedAt());
    }
}
