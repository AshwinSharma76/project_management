package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.user.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeOwnPasswordRequest(
        @NotBlank @Size(max = 72) String currentPassword, @ValidPassword String newPassword) {

    /** Keeps the passwords out of logs. */
    @Override
    public String toString() {
        return "ChangeOwnPasswordRequest[]";
    }
}
