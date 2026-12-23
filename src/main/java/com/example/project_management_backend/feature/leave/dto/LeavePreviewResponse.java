package com.example.project_management_backend.feature.leave.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * @param days what the leave costs
 * @param skipped weekends and holidays inside the leave; they cost nothing
 * @param balances one entry per leave year
 */
public record LeavePreviewResponse(BigDecimal days, List<SkippedDay> skipped, List<YearBalance> balances) {

    /** @param reason "Weekend" or the name of the holiday */
    public record SkippedDay(LocalDate date, String reason) {
    }

    /** Before and after are null when the leave type is unlimited. */
    public record YearBalance(int year, BigDecimal days, BigDecimal before, BigDecimal after) {
    }
}
