package com.example.project_management_backend.feature.activity.repository;

import com.example.project_management_backend.feature.activity.entity.Activity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityRepository extends JpaRepository<Activity, Long> {

    @EntityGraph(attributePaths = {"actor", "task"})
    Page<Activity> findByProjectIdOrderByIdDesc(Long projectId, Pageable pageable);

    @EntityGraph(attributePaths = {"actor", "task"})
    Page<Activity> findByTaskIdOrderByIdDesc(Long taskId, Pageable pageable);
}
