package com.example.project_management_backend.feature.user.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.feature.user.dto.ProfileResponse;
import com.example.project_management_backend.feature.user.service.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Profile", description = "The logged-in user")
@RestController
@RequestMapping("/api/v1/users/me/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    @Operation(summary = "Your own details: role, department, reporting manager, shift, team and projects")
    @GetMapping
    public ApiResponse<ProfileResponse> myProfile() {
        return ApiResponse.success("Profile fetched", profileService.myProfile());
    }
}
