package com.example.project_management_backend.feature.attendance.enums;

public enum DayStatus {
    /** Checked in. */
    PRESENT,
    /** Checked in, with leave for the other half. */
    HALF_DAY,
    LEAVE, HOLIDAY, WEEKEND,
    /** A past working day without check-in and without leave for the whole day. */
    ABSENT
}
