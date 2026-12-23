package com.example.project_management_backend.feature.leave.repository;

import com.example.project_management_backend.feature.leave.entity.LeaveAdjustment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeaveAdjustmentRepository extends JpaRepository<LeaveAdjustment, Long> {

    List<LeaveAdjustment> findByUserIdAndYear(Long userId, int year);
}
