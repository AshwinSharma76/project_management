package com.example.project_management_backend.feature.attendance.dto;

import java.time.Instant;

/** A time that is left out stays as it is. */
public record CorrectAttendanceRequest(Instant checkInAt, Instant checkOutAt) {
}
