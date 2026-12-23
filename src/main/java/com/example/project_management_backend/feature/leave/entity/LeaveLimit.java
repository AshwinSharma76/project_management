package com.example.project_management_backend.feature.leave.entity;

import com.example.project_management_backend.feature.department.entity.Department;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** What one department gets of one leave type, instead of the default of the type. */
@Entity
@Table(name = "leave_limits")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeaveLimit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", updatable = false)
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leave_type_id", updatable = false)
    private LeaveType leaveType;

    @Column(nullable = false)
    private boolean allowed;

    /** Null means unlimited. */
    @Column(precision = 4, scale = 1)
    private BigDecimal daysPerYear;

    public LeaveLimit(Department department, LeaveType leaveType, boolean allowed, BigDecimal daysPerYear) {
        this.department = department;
        this.leaveType = leaveType;
        this.allowed = allowed;
        this.daysPerYear = daysPerYear;
    }
}
