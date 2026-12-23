package com.example.project_management_backend.feature.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Profile fields that can be changed later. */
public record UserRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Pattern(regexp = UserRequest.USERNAME, message = UserRequest.USERNAME_MESSAGE) String username,
        @NotBlank @Email @Size(max = 255) String email) {

    static final String USERNAME = "[A-Za-z0-9._@-]{3,50}";
    static final String USERNAME_MESSAGE = "must be 3 to 50 letters, numbers or . _ @ -";

    public UserRequest {
        fullName = trim(fullName);
        username = trim(username);
        email = trim(email);
    }

    static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
