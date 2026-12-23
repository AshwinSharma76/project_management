package com.example.project_management_backend.feature.leave.service;

import com.example.project_management_backend.feature.leave.dto.AdjustBalanceRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveBalanceResponse;
import com.example.project_management_backend.feature.leave.entity.LeaveType;
import com.example.project_management_backend.feature.user.entity.User;
import java.util.List;

public interface LeaveBalanceService {

    /** @param year leave year; null for the current one */
    List<LeaveBalanceResponse> mine(Integer year);

    List<LeaveBalanceResponse> ofUser(Long userId, Integer year);

    List<LeaveBalanceResponse> adjust(Long userId, AdjustBalanceRequest request);

    /** Without any permission check: for other services. */
    LeaveBalanceResponse calculate(User user, LeaveType type, int year);
}
