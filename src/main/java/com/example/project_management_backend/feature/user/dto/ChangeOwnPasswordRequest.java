package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.user.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** @param otp from the email; only left out while no email account is set up on the server */
public record ChangeOwnPasswordRequest(
        @NotBlank @Size(max = 72) String currentPassword,
        @Pattern(regexp = "[0-9]{6}", message = "must be the 6 digits from the email") String otp,
        @ValidPassword String newPassword) {

    /** Keeps the passwords out of logs. */
    @Override
    public String toString() {
        return "ChangeOwnPasswordRequest[]";
    }
}
