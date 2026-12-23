package com.example.project_management_backend.feature.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The username field also accepts the email address. */
public record LoginRequest(@NotBlank @Size(max = 255) String username, @NotBlank @Size(max = 72) String password) {

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + "]";
    }
}
