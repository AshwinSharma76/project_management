package com.example.project_management_backend.feature.leave.entity;

import com.example.project_management_backend.feature.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

/** Extra days for one user in one year, or fewer when negative. Never changed, only added. */
@Entity
@Table(name = "leave_adjustments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeaveAdjustment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leave_type_id")
    private LeaveType leaveType;

    @Column(name = "leave_year", nullable = false)
    private int year;

    @Column(nullable = false, precision = 4, scale = 1)
    private BigDecimal days;

    @Column(nullable = false, length = 500)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public LeaveAdjustment(User user, LeaveType leaveType, int year, BigDecimal days, String reason, User createdBy) {
        this.user = user;
        this.leaveType = leaveType;
        this.year = year;
        this.days = days;
        this.reason = reason;
        this.createdBy = createdBy;
    }
}
