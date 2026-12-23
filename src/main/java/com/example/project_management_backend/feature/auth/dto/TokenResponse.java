package com.example.project_management_backend.feature.auth.dto;

/** @param expiresIn lifetime of the access token in seconds */
public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {

    /** Keeps the tokens out of logs. */
    @Override
    public String toString() {
        return "TokenResponse[]";
    }
}
