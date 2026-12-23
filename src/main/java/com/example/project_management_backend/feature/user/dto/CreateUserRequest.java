package com.example.project_management_backend.feature.user.dto;

import com.example.project_management_backend.feature.user.validation.ValidPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CreateUserRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Pattern(regexp = UserRequest.USERNAME, message = UserRequest.USERNAME_MESSAGE) String username,
        @NotBlank @Email @Size(max = 255) String email,
        @ValidPassword String password,
        @NotNull Long roleId,
        Long departmentId,
        Long managerId,
        LocalDate joiningDate,
        Long shiftId) {

    public EmploymentRequest employment() {
        return new EmploymentRequest(departmentId, managerId, joiningDate, shiftId);
    }

    public CreateUserRequest {
        fullName = UserRequest.trim(fullName);
        username = UserRequest.trim(username);
        email = UserRequest.trim(email);
    }

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "CreateUserRequest[username=" + username + ", roleId=" + roleId + "]";
    }
}
