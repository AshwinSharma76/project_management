package com.example.project_management_backend.feature.leave.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.feature.leave.dto.AdjustBalanceRequest;
import com.example.project_management_backend.feature.leave.dto.LeaveBalanceResponse;
import com.example.project_management_backend.feature.leave.service.LeaveBalanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Leave balances", description = "How many days of leave are left")
@RestController
@RequestMapping("/api/v1/leave-balances")
@RequiredArgsConstructor
public class LeaveBalanceController {

    private final LeaveBalanceService balanceService;

    @Operation(summary = "Your balance per leave type. Without a year: the current leave year.")
    @GetMapping("/my")
    public ApiResponse<List<LeaveBalanceResponse>> mine(
            @RequestParam(name = "year", required = false) @Min(2000) @Max(2100) Integer year) {
        return ApiResponse.success("Leave balance fetched", balanceService.mine(year));
    }

    @Operation(summary = "Balance of a user you may decide on")
    @GetMapping("/{userId}")
    public ApiResponse<List<LeaveBalanceResponse>> ofUser(@PathVariable("userId") Long userId,
            @RequestParam(name = "year", required = false) @Min(2000) @Max(2100) Integer year) {
        return ApiResponse.success("Leave balance fetched", balanceService.ofUser(userId, year));
    }

    @Operation(summary = "Give a user extra days, or take some away with a negative number")
    @PostMapping("/{userId}/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<List<LeaveBalanceResponse>> adjust(
            @PathVariable("userId") Long userId, @Valid @RequestBody AdjustBalanceRequest request) {
        return ApiResponse.success("Leave balance adjusted", balanceService.adjust(userId, request));
    }
}
