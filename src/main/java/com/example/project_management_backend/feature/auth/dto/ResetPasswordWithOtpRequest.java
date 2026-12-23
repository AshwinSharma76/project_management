package com.example.project_management_backend.feature.auth.dto;

import com.example.project_management_backend.feature.user.validation.ValidPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordWithOtpRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull @Pattern(regexp = "[0-9]{6}", message = "must be the 6 digits from the email") String otp,
        @ValidPassword String newPassword) {

    /** Keeps the OTP and the password out of logs. */
    @Override
    public String toString() {
        return "ResetPasswordWithOtpRequest[email=" + email + "]";
    }
}
