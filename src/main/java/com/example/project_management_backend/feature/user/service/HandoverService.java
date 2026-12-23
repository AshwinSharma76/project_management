package com.example.project_management_backend.feature.user.service;

import com.example.project_management_backend.feature.user.dto.HandoverRequest;
import com.example.project_management_backend.feature.user.dto.OpenWorkResponse;
import com.example.project_management_backend.feature.user.entity.User;

/** Passes on the work of somebody who leaves. */
public interface HandoverService {

    OpenWorkResponse openWork(Long userId);

    /** @return what is still left */
    OpenWorkResponse handOver(Long userId, HandoverRequest request);

    /** @throws com.example.project_management_backend.common.exception.ConflictException while there is open work */
    void requireNothingLeft(User user);
}
