package com.example.project_management_backend.feature.role.repository;

import com.example.project_management_backend.feature.role.entity.Role;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    List<Role> findByLevelGreaterThanOrderByLevelAscNameAsc(int level);
}
