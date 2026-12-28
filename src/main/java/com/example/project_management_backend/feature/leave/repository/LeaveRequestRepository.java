package com.example.project_management_backend.feature.leave.repository;

import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    @EntityGraph(attributePaths = {"user", "user.role", "leaveType", "decidedBy", "cancelledBy"})
    @Query("select r from LeaveRequest r where r.id = :id")
    Optional<LeaveRequest> findWithDetailsById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"user", "leaveType", "decidedBy", "cancelledBy"})
    @Query("select r from LeaveRequest r where r.user.id = :userId and (:status is null or r.status = :status) "
            + "and (:typeId is null or r.leaveType.id = :typeId) "
            + "and (lower(r.reason) like :pattern escape '!' or lower(r.leaveType.name) like :pattern escape '!')")
    Page<LeaveRequest> findMine(@Param("userId") Long userId, @Param("status") LeaveStatus status,
            @Param("typeId") Long typeId, @Param("pattern") String pattern, Pageable pageable);

    /**
     * Leave the actor may decide on.
     *
     * @param all true for everybody below the level, false for the own team only
     */
    @EntityGraph(attributePaths = {"user", "leaveType", "decidedBy", "cancelledBy"})
    @Query("select r from LeaveRequest r join r.user u where u.role.level > :level "
            + "and (:all = true or u.manager.id = :actorId) "
            + "and (:status is null or r.status = :status) and (:userId is null or u.id = :userId) "
            + "and (:typeId is null or r.leaveType.id = :typeId) "
            + "and (:departmentId is null or u.department.id = :departmentId) "
            + "and r.endDate >= :from and r.startDate <= :to "
            + "and (lower(u.fullName) like :pattern escape '!' or lower(u.username) like :pattern escape '!' "
            + "or lower(r.reason) like :pattern escape '!')")
    Page<LeaveRequest> findTeam(@Param("level") int level, @Param("all") boolean all, @Param("actorId") Long actorId,
            @Param("status") LeaveStatus status, @Param("userId") Long userId,
            @Param("departmentId") Long departmentId, @Param("typeId") Long typeId, @Param("from") LocalDate from,
            @Param("to") LocalDate to, @Param("pattern") String pattern, Pageable pageable);

    /** How many wait for the actor; the same rule as in the list of the team. */
    @Query("select count(r) from LeaveRequest r join r.user u where u.role.level > :level "
            + "and (:all = true or u.manager.id = :actorId) and r.status = PENDING")
    long countPending(@Param("level") int level, @Param("all") boolean all, @Param("actorId") Long actorId);

    /** Approved leave of the actor, their department and the users they decide on. */
    @EntityGraph(attributePaths = "user")
    @Query("select r from LeaveRequest r where r.status = 'APPROVED' and r.endDate >= :from and r.startDate <= :to "
            + "and r.user.active = true and (r.user.id = :actorId or r.user.department.id = :departmentId "
            + "or (:approver = true and r.user.role.level > :level and (:all = true or r.user.manager.id = :actorId))) "
            + "order by r.startDate, r.id")
    List<LeaveRequest> findForCalendar(@Param("actorId") Long actorId, @Param("departmentId") Long departmentId,
            @Param("level") int level, @Param("approver") boolean approver, @Param("all") boolean all,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Pending or approved leave of the same department or the same manager at the same time. */
    @EntityGraph(attributePaths = "user")
    @Query("select r from LeaveRequest r where r.status in ('PENDING', 'APPROVED') "
            + "and r.endDate >= :from and r.startDate <= :to and r.user.active = true and r.user.id <> :userId "
            + "and (r.user.department.id = :departmentId or r.user.manager.id = :managerId) "
            + "order by r.startDate, r.id")
    List<LeaveRequest> findColleaguesAway(@Param("userId") Long userId, @Param("departmentId") Long departmentId,
            @Param("managerId") Long managerId, @Param("from") LocalDate from, @Param("to") LocalDate to);
}
