package com.example.project_management_backend.feature.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeOwnEmailRequest(
        @NotBlank @Size(max = 72) String currentPassword, @NotBlank @Email @Size(max = 255) String email) {

    public ChangeOwnEmailRequest {
        email = UserRequest.trim(email);
    }

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "ChangeOwnEmailRequest[]";
    }
}
