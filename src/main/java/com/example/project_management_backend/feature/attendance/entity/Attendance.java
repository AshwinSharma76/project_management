package com.example.project_management_backend.feature.attendance.entity;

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

    /** Who last changed the times by hand; null while they are as recorded. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "corrected_by")
    private User correctedBy;

    public Attendance(User user, LocalDate workDate, Instant checkInAt) {
        this.user = user;
        this.workDate = workDate;
        this.checkInAt = checkInAt;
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
