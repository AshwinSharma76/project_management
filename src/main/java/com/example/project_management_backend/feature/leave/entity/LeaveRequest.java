package com.example.project_management_backend.feature.leave.entity;

import com.example.project_management_backend.feature.leave.enums.HalfDay;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "leave_requests")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeaveRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leave_type_id", updatable = false)
    private LeaveType leaveType;

    @Column(nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(nullable = false, updatable = false)
    private LocalDate endDate;

    /** Only for a leave of a single date; null means whole days. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20, updatable = false)
    private HalfDay halfDay;

    /** Without weekends and holidays. */
    @Column(nullable = false, precision = 4, scale = 1)
    private BigDecimal days;

    @Column(nullable = false, length = 500, updatable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LeaveStatus status = LeaveStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private User decidedBy;

    private Instant decidedAt;

    @Column(length = 500)
    private String decisionNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private User cancelledBy;

    private Instant cancelledAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public LeaveRequest(User user, LeaveType leaveType, LocalDate startDate, LocalDate endDate, HalfDay halfDay,
            BigDecimal days, String reason) {
        this.user = user;
        this.leaveType = leaveType;
        this.startDate = startDate;
        this.endDate = endDate;
        this.halfDay = halfDay;
        this.days = days;
        this.reason = reason;
    }

    /** @param decidedBy null when nobody is above the user and the leave was approved automatically */
    public void decide(LeaveStatus status, User decidedBy, String note) {
        this.status = status;
        this.decidedBy = decidedBy;
        this.decidedAt = Instant.now();
        this.decisionNote = note;
    }

    public void cancel(User cancelledBy) {
        this.status = LeaveStatus.CANCELLED;
        this.cancelledBy = cancelledBy;
        this.cancelledAt = Instant.now();
    }

    /** For a new holiday inside the leave. */
    public void removeDays(BigDecimal removed) {
        this.days = days.subtract(removed);
    }
}
