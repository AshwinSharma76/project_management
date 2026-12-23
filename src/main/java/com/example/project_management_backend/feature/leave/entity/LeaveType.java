package com.example.project_management_backend.feature.leave.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@DynamicUpdate // saves only changed columns, so simultaneous changes do not undo each other
@Table(name = "leave_types")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeaveType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false)
    private boolean paid;

    /** For departments without a limit of their own; null means unlimited. */
    @Column(precision = 4, scale = 1)
    private BigDecimal daysPerYear;

    /** How many days back a leave may start. */
    @Column(nullable = false)
    private int backdateDays;

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    public LeaveType(String name, boolean paid, BigDecimal daysPerYear, int backdateDays, boolean active) {
        update(name, paid, daysPerYear, backdateDays, active);
    }

    public void update(String name, boolean paid, BigDecimal daysPerYear, int backdateDays, boolean active) {
        this.name = name;
        this.paid = paid;
        this.daysPerYear = daysPerYear;
        this.backdateDays = backdateDays;
        this.active = active;
    }
}
