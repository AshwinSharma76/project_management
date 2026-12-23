package com.example.project_management_backend.feature.role.repository;

import com.example.project_management_backend.feature.role.entity.Role;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoleRepository extends JpaRepository<Role, Long> {

    /** Makes a parallel change of the same role wait. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r.id from Role r where r.id = :id")
    Optional<Long> lock(@Param("id") Long id);

    Optional<Role> findByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    /** @param pattern see SearchText */
    @Query("select r from Role r where r.level > :level and (:active is null or r.active = :active) "
            + "and (lower(r.name) like :pattern escape '!' or lower(r.description) like :pattern escape '!')")
    Page<Role> search(@Param("level") int level, @Param("active") Boolean active, @Param("pattern") String pattern,
            Pageable pageable);
}
