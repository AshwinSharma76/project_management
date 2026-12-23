package com.example.project_management_backend.feature.leave.service;

import com.example.project_management_backend.feature.leave.entity.Holiday;
import com.example.project_management_backend.feature.leave.repository.HolidayRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Knows weekends, holidays and leave years. */
@Component
public class WorkCalendar {

    private final HolidayRepository holidayRepository;
    private final Set<DayOfWeek> weekend;
    private final int yearStartMonth;
    private final ZoneId zone;

    public WorkCalendar(HolidayRepository holidayRepository, @Value("${app.leave.weekend}") Set<DayOfWeek> weekend,
            @Value("${app.leave.year-start-month}") int yearStartMonth, @Value("${app.time-zone}") ZoneId zone) {
        this.holidayRepository = holidayRepository;
        this.weekend = weekend;
        this.yearStartMonth = yearStartMonth;
        this.zone = zone;
    }

    public LocalDate today() {
        return LocalDate.now(zone);
    }

    public boolean isWeekend(LocalDate date) {
        return weekend.contains(date.getDayOfWeek());
    }

    /** Names of the holidays by date. */
    public Map<LocalDate, String> holidays(LocalDate from, LocalDate to) {
        return holidayRepository.findByDateBetweenOrderByDateAsc(from, to).stream()
                .collect(Collectors.toMap(Holiday::getDate, Holiday::getName));
    }

    /** A leave year is named after the calendar year it starts in. */
    public int leaveYear(LocalDate date) {
        return date.getMonthValue() >= yearStartMonth ? date.getYear() : date.getYear() - 1;
    }

    public LocalDate yearStart(int year) {
        return LocalDate.of(year, yearStartMonth, 1);
    }

    public LocalDate yearEnd(int year) {
        return yearStart(year + 1).minusDays(1);
    }
}
