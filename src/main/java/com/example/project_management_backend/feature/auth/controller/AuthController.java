package com.example.project_management_backend.feature.auth.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.feature.auth.dto.LoginRequest;
import com.example.project_management_backend.feature.auth.dto.MeResponse;
import com.example.project_management_backend.feature.auth.dto.RefreshTokenRequest;
import com.example.project_management_backend.feature.auth.dto.TokenResponse;
import com.example.project_management_backend.feature.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Authentication", description = "Log in here first, then send the access token with every request")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "Log in with username or email and password")
    @PostMapping("/login")
    public ApiResponse<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success("Login successful", authService.login(request));
    }

    @Operation(summary = "Exchange a refresh token for new tokens. Each refresh token works once.")
    @PostMapping("/refresh")
    public ApiResponse<TokenResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ApiResponse.success("Tokens refreshed", authService.refresh(request.refreshToken()));
    }

    @Operation(summary = "Log out: the refresh token stops working")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
        return ApiResponse.success("Logged out", null);
    }

    @Operation(summary = "Show the logged-in user with role and permissions")
    @GetMapping("/me")
    public ApiResponse<MeResponse> me() {
        return ApiResponse.success("Current user", authService.me());
    }
}
