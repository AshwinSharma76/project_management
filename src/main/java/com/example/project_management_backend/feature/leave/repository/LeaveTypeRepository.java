package com.example.project_management_backend.feature.leave.repository;

import com.example.project_management_backend.feature.leave.entity.LeaveType;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeaveTypeRepository extends JpaRepository<LeaveType, Long> {

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    List<LeaveType> findAllByOrderByIdAsc();

    List<LeaveType> findByActiveTrueOrderByIdAsc();

    /** @param pattern see SearchText */
    @Query("select t from LeaveType t where (:active is null or t.active = :active) "
            + "and lower(t.name) like :pattern escape '!'")
    Page<LeaveType> search(@Param("active") Boolean active, @Param("pattern") String pattern, Pageable pageable);
}
