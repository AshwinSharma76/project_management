package com.example.project_management_backend.feature.leave.entity;

import com.example.project_management_backend.feature.leave.enums.HalfDay;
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
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Half a day that a pending or approved leave takes; a whole day has two of them. A unique constraint on user, date and
 * half makes overlapping leave impossible. Rejected and cancelled leave has none.
 */
@Entity
@Table(name = "leave_slots")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeaveSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", updatable = false)
    private LeaveRequest request;

    @Column(nullable = false, updatable = false)
    private Long userId;

    @Column(name = "leave_date", nullable = false, updatable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private HalfDay half;

    public LeaveSlot(LeaveRequest request, LocalDate date, HalfDay half) {
        this.request = request;
        this.userId = request.getUser().getId();
        this.date = date;
        this.half = half;
    }
}
