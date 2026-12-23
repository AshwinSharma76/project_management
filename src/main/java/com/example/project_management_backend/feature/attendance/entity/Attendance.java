package com.example.project_management_backend.feature.attendance.entity;

import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

/** One working day of one user. */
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

    @Column(nullable = false)
    private Instant checkInAt;

    private Instant checkOutAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WorkMode workMode = WorkMode.OFFICE;

    /** The shift as it was on this day; null for days recorded before there were shifts. */
    @Column(length = 50)
    private String shiftName;

    private Instant shiftStartAt;

    private Instant shiftEndAt;

    @Column(nullable = false)
    private int graceMinutes;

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

    public void plan(String shiftName, Instant shiftStartAt, Instant shiftEndAt, int graceMinutes) {
        this.shiftName = shiftName;
        this.shiftStartAt = shiftStartAt;
        this.shiftEndAt = shiftEndAt;
        this.graceMinutes = graceMinutes;
    }

    public void setResult(int lateMinutes, int overtimeMinutes) {
        this.lateMinutes = lateMinutes;
        this.overtimeMinutes = overtimeMinutes;
    }

    public void checkOut(Instant time) {
        this.checkOutAt = time;
    }

    public void correct(Instant checkInAt, Instant checkOutAt, User correctedBy) {
        this.checkInAt = checkInAt;
        this.checkOutAt = checkOutAt;
        this.correctedBy = correctedBy;
    }
}
