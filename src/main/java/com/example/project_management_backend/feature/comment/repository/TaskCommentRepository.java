package com.example.project_management_backend.feature.comment.repository;

import com.example.project_management_backend.feature.comment.entity.TaskComment;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskCommentRepository extends JpaRepository<TaskComment, Long> {

    /**
     * The first comments of the threads. A thread is found when any of its comments matches; it is gone when all of
     * them were deleted.
     *
     * @param pattern see SearchText
     */
    @EntityGraph(attributePaths = "author")
    @Query("select c from TaskComment c where c.task.id = :taskId and c.parent is null and ("
            + "(c.deletedAt is null and (lower(c.text) like :pattern escape '!' "
            + "or lower(c.author.fullName) like :pattern escape '!')) "
            + "or exists (select r.id from TaskComment r where r.parent = c and r.deletedAt is null "
            + "and (lower(r.text) like :pattern escape '!' or lower(r.author.fullName) like :pattern escape '!')))")
    Page<TaskComment> searchThreads(@Param("taskId") Long taskId, @Param("pattern") String pattern,
            Pageable pageable);

    @EntityGraph(attributePaths = "author")
    List<TaskComment> findByParentIdInAndDeletedAtIsNullOrderByIdAsc(Collection<Long> parentIds);

    /** Waits for a parallel change of the same comment, then shows its result. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from TaskComment c where c.id = :id")
    Optional<TaskComment> findAndLock(@Param("id") Long id);
}
