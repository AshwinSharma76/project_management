package com.example.project_management_backend.feature.leave.repository;

import com.example.project_management_backend.feature.leave.dto.LeaveUsage;
import com.example.project_management_backend.feature.leave.entity.LeaveSlot;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeaveSlotRepository extends JpaRepository<LeaveSlot, Long> {

    @Query("select new com.example.project_management_backend.feature.leave.dto.LeaveUsage("
            + "r.leaveType.id, r.status, count(s)) from LeaveSlot s join s.request r "
            + "where s.userId = :userId and s.date between :from and :to group by r.leaveType.id, r.status")
    List<LeaveUsage> countUsed(@Param("userId") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    @EntityGraph(attributePaths = {"request", "request.leaveType"})
    List<LeaveSlot> findByUserIdAndDateBetweenOrderByDateAscHalfAsc(Long userId, LocalDate from, LocalDate to);

    @Query("select s from LeaveSlot s join s.request r where r.status = APPROVED "
            + "and s.userId in :userIds and s.date between :from and :to")
    List<LeaveSlot> findApproved(@Param("userIds") Collection<Long> userIds, @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    @EntityGraph(attributePaths = {"request", "request.leaveType"})
    @Query("select s from LeaveSlot s join s.request r where r.status = APPROVED and s.date = :date order by s.half")
    List<LeaveSlot> findApprovedOn(@Param("date") LocalDate date);

    @EntityGraph(attributePaths = "request")
    List<LeaveSlot> findByDate(LocalDate date);

    @Modifying
    @Query("delete from LeaveSlot s where s.request.id = :requestId")
    void deleteOfRequest(@Param("requestId") Long requestId);
}
