package com.example.project_management_backend.feature.leave.repository;

import com.example.project_management_backend.feature.leave.entity.LeaveLimit;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeaveLimitRepository extends JpaRepository<LeaveLimit, Long> {

    List<LeaveLimit> findByDepartmentId(Long departmentId);

    @Modifying
    @Query("delete from LeaveLimit l where l.department.id = :departmentId")
    void deleteOfDepartment(@Param("departmentId") Long departmentId);
}
