package com.example.project_management_backend.feature.user.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.feature.user.dto.UserAccessRequest;
import com.example.project_management_backend.feature.user.dto.UserAccessResponse;
import com.example.project_management_backend.feature.user.service.UserAccessService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "User access", description = "Permissions given to or taken from a single user")
@RestController
@RequestMapping("/api/v1/users/{id}/permissions")
@RequiredArgsConstructor
public class UserAccessController {

    private final UserAccessService userAccessService;

    @Operation(summary = "Every permission with what the role says, what was changed for this user, and the result")
    @GetMapping
    public ApiResponse<UserAccessResponse> get(@PathVariable("id") Long id) {
        return ApiResponse.success("User access fetched", userAccessService.get(id));
    }

    @Operation(summary = "Replace what this user may do beyond (given) or below (taken) the role. Counts from the "
            + "next request of the user. You can only give permissions you hold.")
    @PutMapping
    public ApiResponse<UserAccessResponse> set(
            @PathVariable("id") Long id, @Valid @RequestBody UserAccessRequest request) {
        return ApiResponse.success("User access saved", userAccessService.set(id, request));
    }
}
