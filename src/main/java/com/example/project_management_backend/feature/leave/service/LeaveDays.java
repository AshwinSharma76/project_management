package com.example.project_management_backend.feature.leave.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Leave is counted in half days. */
public final class LeaveDays {

    public static final BigDecimal HALF = new BigDecimal("0.5");
    public static final BigDecimal ZERO = new BigDecimal("0.0");

    private LeaveDays() {
    }

    public static BigDecimal ofSlots(long slots) {
        return HALF.multiply(BigDecimal.valueOf(slots));
    }

    /** @param days null is fine: it means unlimited */
    public static boolean isHalfStep(BigDecimal days) {
        return days == null || days.remainder(HALF).signum() == 0;
    }

    /** The share of a year's days for somebody who is there for only some months, rounded to half days. */
    public static BigDecimal share(BigDecimal days, long months) {
        return days.multiply(BigDecimal.valueOf(2 * months)).divide(BigDecimal.valueOf(12), 0, RoundingMode.HALF_UP)
                .multiply(HALF);
    }
}
