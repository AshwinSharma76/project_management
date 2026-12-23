package com.example.project_management_backend.feature.attendance.entity;

import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.time.Instant;

/** From a check-out to the next check-in of the same day. */
@Embeddable
public record WorkBreak(@NotNull Instant startAt, @NotNull Instant endAt) {

    public Duration length() {
        return Duration.between(startAt, endAt);
    }
}
