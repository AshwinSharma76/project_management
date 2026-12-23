package com.example.project_management_backend.feature.user.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.auth.service.PasswordResetService;
import com.example.project_management_backend.feature.user.dto.ChangeOwnEmailRequest;
import com.example.project_management_backend.feature.user.dto.ChangeOwnPasswordRequest;
import com.example.project_management_backend.feature.user.dto.ChangeRoleRequest;
import com.example.project_management_backend.feature.user.dto.CreateUserRequest;
import com.example.project_management_backend.feature.user.dto.EmploymentRequest;
import com.example.project_management_backend.feature.user.dto.ResetPasswordRequest;
import com.example.project_management_backend.feature.user.dto.UserRequest;
import com.example.project_management_backend.feature.user.dto.UserResponse;
import com.example.project_management_backend.feature.user.dto.UserStatusRequest;
import com.example.project_management_backend.feature.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Users", description = "Accounts below your own level")
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final PasswordResetService passwordResetService;

    @Operation(summary = "Create a user. Username and email must be unique (409).")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        return ApiResponse.success("User created", userService.create(request));
    }

    @Operation(summary = "List users below your own level. Search looks in full name, username and email. "
            + "Sort: fullName, username, email, role, department, manager, joiningDate, createdAt.")
    @GetMapping
    public ApiResponse<PageResponse<UserResponse>> list(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "roleId", required = false) Long roleId,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Users fetched",
                userService.list(roleId, departmentId, active, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Get one user")
    @GetMapping("/{id}")
    public ApiResponse<UserResponse> get(@PathVariable("id") Long id) {
        return ApiResponse.success("User fetched", userService.get(id));
    }

    @Operation(summary = "Update full name, username and email. Username and email must be unique (409).")
    @PutMapping("/{id}")
    public ApiResponse<UserResponse> update(@PathVariable("id") Long id, @Valid @RequestBody UserRequest request) {
        return ApiResponse.success("User updated", userService.update(id, request));
    }

    @Operation(summary = "Set department, reporting manager and joining date. Left out values are removed.")
    @PutMapping("/{id}/employment")
    public ApiResponse<UserResponse> changeEmployment(
            @PathVariable("id") Long id, @Valid @RequestBody EmploymentRequest request) {
        return ApiResponse.success("User employment updated", userService.changeEmployment(id, request));
    }

    @Operation(summary = "Give a user another active role below your own level")
    @PatchMapping("/{id}/role")
    public ApiResponse<UserResponse> changeRole(
            @PathVariable("id") Long id, @Valid @RequestBody ChangeRoleRequest request) {
        return ApiResponse.success("User role changed", userService.changeRole(id, request.roleId()));
    }

    @Operation(summary = "Activate or deactivate a user. Deactivated users are locked out immediately. "
            + "409 while the user still has open work, see handover; ignoreOpenWork skips that.")
    @PatchMapping("/{id}/status")
    public ApiResponse<UserResponse> changeStatus(
            @PathVariable("id") Long id, @Valid @RequestBody UserStatusRequest request) {
        return ApiResponse.success(request.active() ? "User activated" : "User deactivated",
                userService.changeStatus(id, request.active(), request.ignoreOpenWork()));
    }

    @Operation(summary = "Set a new password for a user who forgot theirs")
    @PatchMapping("/{id}/password")
    public ApiResponse<Void> resetPassword(
            @PathVariable("id") Long id, @Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(id, request.newPassword());
        return ApiResponse.success("Password reset", null);
    }

    @Operation(summary = "Change your own email address. Only for the administrator (403); others ask one.")
    @PatchMapping("/me/email")
    public ApiResponse<UserResponse> changeOwnEmail(@Valid @RequestBody ChangeOwnEmailRequest request) {
        return ApiResponse.success("Email changed", userService.changeOwnEmail(request));
    }

    @Operation(summary = "Email yourself the OTP that is needed to change your password")
    @PostMapping("/me/password/otp")
    public ApiResponse<Void> requestOwnOtp() {
        return ApiResponse.success("OTP sent to " + passwordResetService.requestOwnOtp(), null);
    }

    @Operation(summary = "Change your own password with the current one and the OTP from the email. "
            + "You have to log in again afterwards.")
    @PatchMapping("/me/password")
    public ApiResponse<Void> changeOwnPassword(@Valid @RequestBody ChangeOwnPasswordRequest request) {
        userService.changeOwnPassword(request);
        return ApiResponse.success("Password changed. Please log in again.", null);
    }
}
