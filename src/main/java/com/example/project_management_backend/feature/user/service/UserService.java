package com.example.project_management_backend.feature.user.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.user.dto.ChangeOwnEmailRequest;
import com.example.project_management_backend.feature.user.dto.ChangeOwnPasswordRequest;
import com.example.project_management_backend.feature.user.dto.CreateUserRequest;
import com.example.project_management_backend.feature.user.dto.EmploymentRequest;
import com.example.project_management_backend.feature.user.dto.UserRequest;
import com.example.project_management_backend.feature.user.dto.UserResponse;

public interface UserService {

    UserResponse create(CreateUserRequest request);

    PageResponse<UserResponse> list(Long roleId, Long departmentId, Boolean active, ListQuery query);

    UserResponse get(Long id);

    UserResponse update(Long id, UserRequest request);

    /** Department, reporting manager and joining date. */
    UserResponse changeEmployment(Long id, EmploymentRequest request);

    UserResponse changeRole(Long id, Long roleId);

    UserResponse changeStatus(Long id, boolean active, boolean ignoreOpenWork);

    void resetPassword(Long id, String newPassword);

    /** Needs no permission: everybody may change their own password. */
    /** Only for the administrator, whom nobody else can edit. Needs the current password. */
    UserResponse changeOwnEmail(ChangeOwnEmailRequest request);

    void changeOwnPassword(ChangeOwnPasswordRequest request);
}
