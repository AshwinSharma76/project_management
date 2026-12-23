package com.example.project_management_backend.feature.permission.repository;

import com.example.project_management_backend.feature.permission.entity.Permission;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionRepository extends JpaRepository<Permission, Long> {

    List<Permission> findAllByOrderByIdAsc();
}
