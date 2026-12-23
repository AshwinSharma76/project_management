package com.example.project_management_backend.feature.comment.repository;

import com.example.project_management_backend.feature.comment.entity.TaskComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskCommentRepository extends JpaRepository<TaskComment, Long> {

    /** @param pattern see SearchText */
    @EntityGraph(attributePaths = "author")
    @Query("select c from TaskComment c where c.task.id = :taskId "
            + "and (lower(c.text) like :pattern escape '!' or lower(c.author.fullName) like :pattern escape '!')")
    Page<TaskComment> search(@Param("taskId") Long taskId, @Param("pattern") String pattern, Pageable pageable);
}
