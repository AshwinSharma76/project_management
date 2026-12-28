package com.example.project_management_backend.feature.attendance.dto;

import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How many users are present, on leave and so on.
 *
 * @param holiday name of the holiday; null on other days
 * @param total active users below the own level
 * @param notRecorded users about whom nothing is known yet: no entry and no leave for the whole day
 * @param fromHome present or half day, working from home
 * @param late present or half day, after the grace time
 * @param byStatus every status, 0 included
 */
public record DayStats(LocalDate date, String holiday, long total, long notRecorded, long fromHome, long late,
        Map<DayStatus, Long> byStatus) {

    public static DayStats from(LocalDate date, String holiday, List<DayEntryResponse> entries) {
        Map<DayStatus, Long> byStatus = new EnumMap<>(DayStatus.class);
        for (DayStatus status : DayStatus.values()) {
            byStatus.put(status, entries.stream().filter(e -> e.status() == status).count());
        }
        return new DayStats(date, holiday, entries.size(),
                entries.stream().filter(e -> e.status() == null).count(),
                entries.stream().filter(e -> e.workMode() == WorkMode.HOME).count(),
                entries.stream().filter(e -> e.lateMinutes() > 0).count(), byStatus);
    }
}
