package com.example.project_management_backend.feature.attendance.repository;

import com.example.project_management_backend.feature.attendance.entity.AttendanceCorrection;
import com.example.project_management_backend.feature.attendance.enums.CorrectionStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceCorrectionRepository extends JpaRepository<AttendanceCorrection, Long> {

    boolean existsByUserIdAndWorkDateAndStatus(Long userId, LocalDate workDate, CorrectionStatus status);

    /** Waits for a parallel decision, then shows its result. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AttendanceCorrection c where c.id = :id")
    Optional<AttendanceCorrection> findAndLock(@Param("id") Long id);

    /** @param pattern see SearchText */
    @EntityGraph(attributePaths = {"user", "decidedBy"})
    @Query("select c from AttendanceCorrection c where c.user.id = :userId "
            + "and (:status is null or c.status = :status) and lower(c.reason) like :pattern escape '!'")
    Page<AttendanceCorrection> findMine(@Param("userId") Long userId, @Param("status") CorrectionStatus status,
            @Param("pattern") String pattern, Pageable pageable);

    /**
     * Corrections the actor may decide on.
     *
     * @param all true for everybody below the level, false for the own team only
     */
    @EntityGraph(attributePaths = {"user", "decidedBy"})
    @Query("select c from AttendanceCorrection c join c.user u where u.role.level > :level "
            + "and (:all = true or u.manager.id = :actorId) and (:status is null or c.status = :status) "
            + "and (:userId is null or u.id = :userId) "
            + "and (lower(u.fullName) like :pattern escape '!' or lower(u.username) like :pattern escape '!' "
            + "or lower(c.reason) like :pattern escape '!')")
    Page<AttendanceCorrection> findTeam(@Param("level") int level, @Param("all") boolean all,
            @Param("actorId") Long actorId, @Param("status") CorrectionStatus status, @Param("userId") Long userId,
            @Param("pattern") String pattern, Pageable pageable);

    /** How many wait for the actor; the same rule as in the list of the team. */
    @Query("select count(c) from AttendanceCorrection c join c.user u where u.role.level > :level "
            + "and (:all = true or u.manager.id = :actorId) and c.status = PENDING")
    long countPending(@Param("level") int level, @Param("all") boolean all, @Param("actorId") Long actorId);
}
