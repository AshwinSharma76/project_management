package com.example.project_management_backend.feature.user.service;

import com.example.project_management_backend.feature.user.dto.UserAccessRequest;
import com.example.project_management_backend.feature.user.dto.UserAccessResponse;

/** What a single user may do beyond or below the role. */
public interface UserAccessService {

    UserAccessResponse get(Long userId);

    /** Replaces everything that was given to or taken from this user before. */
    UserAccessResponse set(Long userId, UserAccessRequest request);
}
