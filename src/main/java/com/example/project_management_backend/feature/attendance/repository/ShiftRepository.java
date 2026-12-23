package com.example.project_management_backend.feature.attendance.repository;

import com.example.project_management_backend.feature.attendance.entity.Shift;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShiftRepository extends JpaRepository<Shift, Long> {

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    Optional<Shift> findByDefaultShiftTrue();

    /** @param pattern see SearchText */
    @Query("select s from Shift s where (:active is null or s.active = :active) "
            + "and lower(s.name) like :pattern escape '!'")
    Page<Shift> search(@Param("active") Boolean active, @Param("pattern") String pattern, Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Shift s set s.defaultShift = false where s.defaultShift = true")
    void clearDefault();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Shift s set s.defaultShift = true where s.id = :id")
    void setDefault(@Param("id") Long id);
}
