package com.example.project_management_backend.feature.auth.service;

import com.example.project_management_backend.feature.auth.dto.ResetPasswordWithOtpRequest;
import com.example.project_management_backend.feature.user.entity.User;

public interface PasswordResetService {

    /** Emails an OTP. Never tells the caller whether an account with this email exists. */
    void requestOtp(String email);

    /**
     * Emails an OTP to the logged-in user, who wants to change the password.
     *
     * @return the address, partly hidden
     */
    String requestOwnOtp();

    /** False while no email account is set up: then nobody can get an OTP. */
    boolean isAvailable();

    /** Counts a wrong attempt and refuses it; the right OTP works once. */
    void useOtp(User user, String otp);

    /** Sets the new password and ends all sessions of the user. */
    void resetPassword(ResetPasswordWithOtpRequest request);
}
