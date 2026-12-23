package com.example.project_management_backend.feature.user.service;

import com.example.project_management_backend.feature.user.dto.ProfileResponse;

public interface ProfileService {

    /** Everything about the logged-in user in one answer. */
    ProfileResponse myProfile();
}
