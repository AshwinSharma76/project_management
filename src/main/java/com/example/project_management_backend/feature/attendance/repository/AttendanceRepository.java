package com.example.project_management_backend.feature.attendance.repository;

import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    boolean existsByUserIdAndWorkDate(Long userId, LocalDate workDate);

    Optional<Attendance> findByUserIdAndWorkDate(Long userId, LocalDate workDate);

    boolean existsByUserIdAndWorkDateAndCheckOutAtAfter(Long userId, LocalDate workDate, Instant time);

    String OPEN = "select a from Attendance a where a.user.id = :userId and a.checkOutAt is null "
            + "and (a.checkInAt > :after or exists (select 1 from Attendance d join d.breaks b "
            + "where d = a and b.endAt > :after)) order by a.id desc limit 1";

    /** The day without a check-out whose last check-in is after this time. */
    @Query(OPEN)
    Optional<Attendance> findOpen(@Param("userId") Long userId, @Param("after") Instant after);

    /** Waits for a parallel change of the same day, then shows its result. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(OPEN)
    Optional<Attendance> findAndLockOpen(@Param("userId") Long userId, @Param("after") Instant after);

    /** Waits for a parallel change of the same day, then shows its result. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Attendance a where a.id = :id")
    Optional<Attendance> findAndLock(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Attendance a where a.user.id = :userId and a.workDate = :date")
    Optional<Attendance> findAndLockDay(@Param("userId") Long userId, @Param("date") LocalDate date);

    List<Attendance> findByWorkDate(LocalDate workDate);

    @EntityGraph(attributePaths = {"user", "correctedBy"})
    List<Attendance> findByUserIdAndWorkDateBetweenOrderByWorkDateAsc(Long userId, LocalDate from, LocalDate to);

    /** @param level only users with a greater level number */
    @EntityGraph(attributePaths = {"user", "correctedBy"})
    @Query("select a from Attendance a join a.user u where u.role.level > :level "
            + "and a.workDate between :from and :to and (:userId is null or u.id = :userId) "
            + "and (:mode is null or a.workMode = :mode) and (:late is null or (:late = true and a.lateMinutes > 0) "
            + "or (:late = false and a.lateMinutes = 0)) "
            + "and (lower(u.fullName) like :pattern escape '!' or lower(u.username) like :pattern escape '!')")
    Page<Attendance> search(@Param("level") int level, @Param("from") LocalDate from, @Param("to") LocalDate to,
            @Param("userId") Long userId, @Param("mode") WorkMode mode, @Param("late") Boolean late,
            @Param("pattern") String pattern, Pageable pageable);
}
