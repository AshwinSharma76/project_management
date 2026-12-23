package com.example.project_management_backend.feature.leave.repository;

import com.example.project_management_backend.feature.leave.entity.Holiday;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {

    boolean existsByDate(LocalDate date);

    /** @param pattern see SearchText */
    @Query("select h from Holiday h where h.date between :from and :to and lower(h.name) like :pattern escape '!'")
    Page<Holiday> search(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("pattern") String pattern,
            Pageable pageable);

    List<Holiday> findByDateBetweenOrderByDateAsc(LocalDate from, LocalDate to);
}
