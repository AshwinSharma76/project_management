package com.example.project_management_backend.feature.user.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.feature.user.dto.HandoverRequest;
import com.example.project_management_backend.feature.user.dto.OpenWorkResponse;
import com.example.project_management_backend.feature.user.service.HandoverService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Users", description = "Accounts below your own level")
@RestController
@RequestMapping("/api/v1/users/{id}/handover")
@RequiredArgsConstructor
public class HandoverController {

    private final HandoverService handoverService;

    @Operation(summary = "What a user leaves behind: open tasks, own projects and the people who report to them")
    @GetMapping
    public ApiResponse<OpenWorkResponse> openWork(@PathVariable("id") Long id) {
        return ApiResponse.success("Open work fetched", handoverService.openWork(id));
    }

    @Operation(summary = "Give open tasks, projects and team to others. Answers with what is still left.")
    @PostMapping
    public ApiResponse<OpenWorkResponse> handOver(
            @PathVariable("id") Long id, @RequestBody HandoverRequest request) {
        return ApiResponse.success("Work handed over", handoverService.handOver(id, request));
    }
}
