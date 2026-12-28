package com.example.project_management_backend.feature.attendance.enums;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What is written into a cell of the attendance sheet. */
@Getter
@RequiredArgsConstructor
public enum AttendanceCode {
    P("P", "Present", DayStatus.PRESENT, WorkMode.OFFICE),
    WFH("WFH", "Present, worked from home", DayStatus.PRESENT, WorkMode.HOME),
    HD("HD", "Half day", DayStatus.HALF_DAY, WorkMode.OFFICE),
    HD_WFH("HD-WFH", "Half day, worked from home", DayStatus.HALF_DAY, WorkMode.HOME),
    A("A", "Absent", DayStatus.ABSENT, null),
    L("L", "Leave", DayStatus.LEAVE, null),
    H("H", "Holiday or weekend", DayStatus.HOLIDAY, null);

    private final String text;
    private final String meaning;
    private final DayStatus status;
    /** Null when nobody works. */
    private final WorkMode workMode;

    public static Optional<AttendanceCode> parse(String text) {
        String wanted = text.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).filter(c -> c.text.equals(wanted)).findFirst();
    }

    public static AttendanceCode of(DayStatus status, WorkMode workMode) {
        return Arrays.stream(values())
                .filter(c -> c.status == status && (c.workMode == null || c.workMode == workMode))
                .findFirst().orElseThrow();
    }

    public static List<String> texts() {
        return Arrays.stream(values()).map(AttendanceCode::getText).toList();
    }
}
