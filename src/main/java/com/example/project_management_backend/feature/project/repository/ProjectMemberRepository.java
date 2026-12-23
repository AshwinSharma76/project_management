package com.example.project_management_backend.feature.project.repository;

import com.example.project_management_backend.feature.project.entity.ProjectMember;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, Long> {

    boolean existsByProjectIdAndUserId(Long projectId, Long userId);

    @EntityGraph(attributePaths = {"user", "user.role"})
    Optional<ProjectMember> findByProjectIdAndUserId(Long projectId, Long userId);

    @EntityGraph(attributePaths = {"user", "user.role"})
    List<ProjectMember> findByProjectIdOrderByUserFullNameAscIdAsc(Long projectId);
}
