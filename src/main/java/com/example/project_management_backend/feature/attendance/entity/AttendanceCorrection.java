package com.example.project_management_backend.feature.attendance.entity;

import com.example.project_management_backend.feature.attendance.enums.CorrectionStatus;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;

/** A user asks to change the recorded times of a day, or to add a day without a check-in. */
@Entity
@Table(name = "attendance_corrections")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttendanceCorrection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", updatable = false)
    private User user;

    @Column(nullable = false, updatable = false)
    private LocalDate workDate;

    @Column(nullable = false, updatable = false)
    private Instant checkInAt;

    @Column(updatable = false)
    private Instant checkOutAt;

    @ElementCollection
    @CollectionTable(name = "attendance_correction_breaks", joinColumns = @JoinColumn(name = "correction_id"))
    @OrderBy("startAt")
    @BatchSize(size = 100)
    private List<WorkBreak> breaks = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private WorkMode workMode;

    /** What was recorded when the user asked; null without a check-in. */
    @Column(updatable = false)
    private Instant oldCheckInAt;

    @Column(updatable = false)
    private Instant oldCheckOutAt;

    @Column(nullable = false, updatable = false)
    private int oldBreakMinutes;

    @Column(nullable = false, updatable = false, length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CorrectionStatus status = CorrectionStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private User decidedBy;

    private Instant decidedAt;

    @Column(length = 500)
    private String decisionNote;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** @param old null without a check-in on this day */
    public AttendanceCorrection(User user, LocalDate workDate, Instant checkInAt, Instant checkOutAt,
            List<WorkBreak> breaks, WorkMode workMode, Attendance old, String reason) {
        this.user = user;
        this.workDate = workDate;
        this.checkInAt = checkInAt;
        this.checkOutAt = checkOutAt;
        this.breaks.addAll(breaks);
        this.workMode = workMode;
        this.oldCheckInAt = old == null ? null : old.getCheckInAt();
        this.oldCheckOutAt = old == null ? null : old.getCheckOutAt();
        this.oldBreakMinutes = old == null ? 0 : (int) old.breakTime().toMinutes();
        this.reason = reason;
    }

    /** @param decidedBy null for an automatic decision or a cancellation */
    public void decide(CorrectionStatus status, User decidedBy, String note) {
        this.status = status;
        this.decidedBy = decidedBy;
        this.decidedAt = Instant.now();
        this.decisionNote = note;
    }
}
