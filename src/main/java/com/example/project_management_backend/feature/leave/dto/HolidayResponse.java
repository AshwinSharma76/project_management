package com.example.project_management_backend.feature.leave.dto;

import com.example.project_management_backend.feature.leave.entity.Holiday;
import java.time.LocalDate;

public record HolidayResponse(Long id, LocalDate date, String name) {

    public static HolidayResponse from(Holiday holiday) {
        return new HolidayResponse(holiday.getId(), holiday.getDate(), holiday.getName());
    }
}
