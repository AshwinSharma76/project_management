package com.example.project_management_backend.feature.attendance.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

/** Planned working hours. A shift that ends before it starts ends on the next day. */
@Entity
@DynamicUpdate // saves only changed columns, so simultaneous changes do not undo each other
@Table(name = "shifts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shift {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private LocalTime endTime;

    /** Arriving up to this many minutes after the start is not late. */
    @Column(nullable = false)
    private int graceMinutes;

    /** Part of the shift that is not work, for example lunch. */
    @Column(nullable = false)
    private int breakMinutes;

    /** Null for the usual time, see {@link #halfDayBefore()}. */
    @Getter(AccessLevel.NONE)
    private LocalTime halfDayBefore;

    /** For users without a shift of their own. There is only one. */
    @Column(nullable = false)
    private boolean defaultShift;

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    public Shift(String name, LocalTime startTime, LocalTime endTime, int graceMinutes, int breakMinutes) {
        update(name, startTime, endTime, graceMinutes, breakMinutes);
    }

    public void update(String name, LocalTime startTime, LocalTime endTime, int graceMinutes, int breakMinutes) {
        this.name = name;
        this.startTime = startTime;
        this.endTime = endTime;
        this.graceMinutes = graceMinutes;
        this.breakMinutes = breakMinutes;
    }

    /** @param time leaving earlier makes it half a day; null for two hours before the end */
    public void setHalfDayBefore(LocalTime time) {
        this.halfDayBefore = time;
    }

    /** Usually two hours before the end, but never in the first half of a short shift. */
    public LocalTime halfDayBefore() {
        if (halfDayBefore != null) {
            return halfDayBefore;
        }
        long minutes = sinceStart(endTime).toMinutes();
        return startTime.plusMinutes(Math.max(minutes - 120, minutes / 2));
    }

    public boolean contains(LocalTime time) {
        return !time.equals(startTime) && sinceStart(time).compareTo(sinceStart(endTime)) <= 0;
    }

    private Duration sinceStart(LocalTime time) {
        Duration length = Duration.between(startTime, time);
        return length.isNegative() ? length.plusDays(1) : length;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant startAt(LocalDate date, ZoneId zone) {
        return date.atTime(startTime).atZone(zone).toInstant();
    }

    public Instant endAt(LocalDate date, ZoneId zone) {
        return (endsNextDay() ? date.plusDays(1) : date).atTime(endTime).atZone(zone).toInstant();
    }

    public Instant halfDayBeforeAt(LocalDate date, ZoneId zone) {
        LocalTime time = halfDayBefore();
        return (time.isBefore(startTime) ? date.plusDays(1) : date).atTime(time).atZone(zone).toInstant();
    }

    public boolean endsNextDay() {
        return endTime.isBefore(startTime);
    }
}
