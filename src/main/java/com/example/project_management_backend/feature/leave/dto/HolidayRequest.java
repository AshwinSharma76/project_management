package com.example.project_management_backend.feature.leave.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record HolidayRequest(@NotNull LocalDate date, @NotBlank @Size(max = 100) String name) {

    public HolidayRequest {
        name = name == null ? null : name.trim();
    }
}
