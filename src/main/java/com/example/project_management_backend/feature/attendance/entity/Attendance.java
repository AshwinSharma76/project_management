package com.example.project_management_backend.feature.attendance.entity;

import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.user.entity.User;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.DynamicUpdate;

/** What is recorded about one day of one user. Days without an entry follow from the calendar and approved leave. */
@Entity
@DynamicUpdate // saves only changed columns, so simultaneous changes do not undo each other
@Table(name = "attendance")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Attendance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", updatable = false)
    private User user;

    /** The day of the check-in, also when the check-out is after midnight. */
    @Column(nullable = false, updatable = false)
    private LocalDate workDate;

    /**
     * Written by hand instead of following from the times: HALF_DAY, ABSENT, LEAVE or HOLIDAY. Null when the user
     * worked and the times decide.
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private DayStatus mark;

    /** The mark, or what follows from the times and approved leave. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DayStatus status = DayStatus.PRESENT;

    /** The first check-in of the day; null when it is not known. A day that is marked as absent keeps its times. */
    private Instant checkInAt;

    /** The last check-out; null when it is not known. */
    private Instant checkOutAt;

    @ElementCollection
    @CollectionTable(name = "attendance_breaks", joinColumns = @JoinColumn(name = "attendance_id"))
    @OrderBy("startAt")
    @BatchSize(size = 100)
    private List<WorkBreak> breaks = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WorkMode workMode = WorkMode.OFFICE;

    /** The shift as it was on this day; null for days recorded before there were shifts. */
    @Column(length = 50)
    private String shiftName;

    private Instant shiftStartAt;

    private Instant shiftEndAt;

    /** Leaving earlier makes it half a day; null for days recorded before there was this rule. */
    private Instant halfDayBeforeAt;

    @Column(nullable = false)
    private int graceMinutes;

    /** Break that is part of the shift. */
    @Column(nullable = false)
    private int plannedBreakMinutes;

    /** A weekend or a holiday: nobody is late, and all work is overtime. */
    @Column(nullable = false)
    private boolean dayOff;

    /** After the start of the shift; 0 within the grace time. */
    @Column(nullable = false)
    private int lateMinutes;

    /** Work beyond the length of the shift. */
    @Column(nullable = false)
    private int overtimeMinutes;

    /** Who last changed the times by hand; null while they are as recorded. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "corrected_by")
    private User correctedBy;

    /** @param checkInAt may be null */
    public Attendance(User user, LocalDate workDate, Instant checkInAt) {
        this.user = user;
        this.workDate = workDate;
        this.checkInAt = checkInAt;
    }

    public void setWorkMode(WorkMode workMode) {
        this.workMode = workMode;
    }

    public void setDayOff(boolean dayOff) {
        this.dayOff = dayOff;
    }

    public void plan(String shiftName, Instant shiftStartAt, Instant shiftEndAt, Instant halfDayBeforeAt,
            int graceMinutes, int plannedBreakMinutes) {
        this.shiftName = shiftName;
        this.shiftStartAt = shiftStartAt;
        this.shiftEndAt = shiftEndAt;
        this.halfDayBeforeAt = halfDayBeforeAt;
        this.graceMinutes = graceMinutes;
        this.plannedBreakMinutes = plannedBreakMinutes;
    }

    public boolean isWorked() {
        return mark == null || mark.isWorked();
    }

    /**
     * What somebody wrote about the day. Half a day that follows from the times stays that way, so that it becomes a
     * whole day when the times are corrected.
     */
    public void mark(DayStatus wanted) {
        boolean fromTimes = wanted == DayStatus.PRESENT
                || wanted == DayStatus.HALF_DAY && mark == null && status == DayStatus.HALF_DAY;
        this.mark = fromTimes ? null : wanted;
    }

    public void setHalfDayBeforeAt(Instant time) {
        this.halfDayBeforeAt = time;
    }

    public void setCorrectedBy(User correctedBy) {
        this.correctedBy = correctedBy;
    }

    public void setResult(DayStatus status, int lateMinutes, int overtimeMinutes) {
        this.status = status;
        this.lateMinutes = lateMinutes;
        this.overtimeMinutes = overtimeMinutes;
    }

    public Duration breakTime() {
        return breaks.stream().map(WorkBreak::length).reduce(Duration.ZERO, Duration::plus);
    }

    /** The user worked at these times, also when the day was marked as absent before. */
    public void correct(Instant checkInAt, Instant checkOutAt, List<WorkBreak> breaks, User correctedBy) {
        if (!isWorked()) {
            this.mark = null;
        }
        this.checkInAt = checkInAt;
        this.checkOutAt = checkOutAt;
        if (!breaks.equals(this.breaks)) { // in this order: a list of Hibernate only equals itself
            this.breaks.clear();
            this.breaks.addAll(breaks);
        }
        this.correctedBy = correctedBy;
    }
}
