package com.example.project_management_backend.feature.user.service;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.user.dto.ChangeOwnPasswordRequest;
import com.example.project_management_backend.feature.user.dto.CreateUserRequest;
import com.example.project_management_backend.feature.user.dto.UserRequest;
import com.example.project_management_backend.feature.user.dto.UserResponse;

public interface UserService {

    UserResponse create(CreateUserRequest request);

    PageResponse<UserResponse> list(String search, Long roleId, Boolean active, int page, int size);

    UserResponse get(Long id);

    UserResponse update(Long id, UserRequest request);

    UserResponse changeRole(Long id, Long roleId);

    UserResponse changeStatus(Long id, boolean active);

    void resetPassword(Long id, String newPassword);

    /** Needs no permission: everybody may change their own password. */
    void changeOwnPassword(ChangeOwnPasswordRequest request);
}
