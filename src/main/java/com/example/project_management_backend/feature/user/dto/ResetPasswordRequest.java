package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.user.validation.ValidPassword;

public record ResetPasswordRequest(@ValidPassword String newPassword) {

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "ResetPasswordRequest[]";
    }
}
