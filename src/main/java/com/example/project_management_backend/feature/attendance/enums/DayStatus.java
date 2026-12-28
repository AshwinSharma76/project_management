package com.example.project_management_backend.feature.attendance.enums;

public enum DayStatus {
    PRESENT,
    /** Worked for half of the day. The other half is approved leave, or otherwise absence. */
    HALF_DAY,
    LEAVE, HOLIDAY, WEEKEND,
    /** Also a past working day without any entry and without leave for the whole day. */
    ABSENT;

    public boolean isWorked() {
        return this == PRESENT || this == HALF_DAY;
    }
}
