package com.example.project_management_backend.feature.attendance.repository;

import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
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

    Optional<Attendance> findByUserIdAndWorkDate(Long userId, LocalDate workDate);

    /** Waits for a parallel change of the same day, then shows its result. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Attendance a where a.id = :id")
    Optional<Attendance> findAndLock(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Attendance a where a.user.id = :userId and a.workDate = :date")
    Optional<Attendance> findAndLockDay(@Param("userId") Long userId, @Param("date") LocalDate date);

    /** Waits for parallel changes of these days, then shows their results. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Attendance a where a.user.id in :userIds and a.workDate between :from and :to order by a.id")
    List<Attendance> findAndLockDays(@Param("userIds") Collection<Long> userIds, @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    List<Attendance> findByUserIdInAndWorkDateBetween(Collection<Long> userIds, LocalDate from, LocalDate to);

    List<Attendance> findByWorkDate(LocalDate workDate);

    @EntityGraph(attributePaths = {"user", "correctedBy"})
    List<Attendance> findByUserIdAndWorkDateBetweenOrderByWorkDateAsc(Long userId, LocalDate from, LocalDate to);

    /**
     * With a work mode or late minutes only days on which somebody worked.
     *
     * @param level only users with a greater level number
     */
    @EntityGraph(attributePaths = {"user", "correctedBy"})
    @Query("select a from Attendance a join a.user u where u.role.level > :level "
            + "and a.workDate between :from and :to and (:userId is null or u.id = :userId) "
            + "and (:status is null or a.status = :status) "
            + "and ((:mode is null and :late is null) or a.status in (PRESENT, HALF_DAY)) "
            + "and (:mode is null or a.workMode = :mode) and (:late is null or (:late = true and a.lateMinutes > 0) "
            + "or (:late = false and a.lateMinutes = 0)) "
            + "and (lower(u.fullName) like :pattern escape '!' or lower(u.username) like :pattern escape '!')")
    Page<Attendance> search(@Param("level") int level, @Param("from") LocalDate from, @Param("to") LocalDate to,
            @Param("userId") Long userId, @Param("status") DayStatus status, @Param("mode") WorkMode mode,
            @Param("late") Boolean late, @Param("pattern") String pattern, Pageable pageable);
}
