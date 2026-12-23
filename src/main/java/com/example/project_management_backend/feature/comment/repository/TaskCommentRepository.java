package com.example.project_management_backend.feature.comment.repository;

import com.example.project_management_backend.feature.comment.entity.TaskComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskCommentRepository extends JpaRepository<TaskComment, Long> {

    @EntityGraph(attributePaths = "author")
    Page<TaskComment> findByTaskIdOrderByIdAsc(Long taskId, Pageable pageable);
}
