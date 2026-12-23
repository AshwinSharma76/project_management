package com.example.project_management_backend.feature.auth.service;

import com.example.project_management_backend.feature.auth.dto.ResetPasswordWithOtpRequest;

public interface PasswordResetService {

    /** Emails an OTP. Never tells the caller whether an account with this email exists. */
    void requestOtp(String email);

    /** Sets the new password and ends all sessions of the user. */
    void resetPassword(ResetPasswordWithOtpRequest request);
}
