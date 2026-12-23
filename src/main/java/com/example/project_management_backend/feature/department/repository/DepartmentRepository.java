package com.example.project_management_backend.feature.department.repository;

import com.example.project_management_backend.feature.department.entity.Department;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DepartmentRepository extends JpaRepository<Department, Long> {

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    /** @param pattern see SearchText */
    @Query("select d from Department d where (:active is null or d.active = :active) "
            + "and lower(d.name) like :pattern escape '!'")
    Page<Department> search(@Param("active") Boolean active, @Param("pattern") String pattern, Pageable pageable);
}
