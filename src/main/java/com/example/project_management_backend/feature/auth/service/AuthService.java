package com.example.project_management_backend.feature.auth.service;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.feature.auth.dto.LoginRequest;
import com.example.project_management_backend.feature.auth.dto.MeResponse;
import com.example.project_management_backend.feature.auth.dto.TokenResponse;
import java.util.Optional;

public interface AuthService {

    TokenResponse login(LoginRequest request);

    /** Each refresh token works once. Seeing a used one again means it was stolen, so every session is ended. */
    TokenResponse refresh(String refreshToken);

    /** Succeeds for unknown tokens too: the caller is logged out either way. */
    void logout(String refreshToken);

    MeResponse me();

    /** Used by the security filter on every request with a token. */
    Optional<Actor> authenticate(String accessToken);
}
