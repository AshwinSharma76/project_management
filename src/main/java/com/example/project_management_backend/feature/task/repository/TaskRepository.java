package com.example.project_management_backend.feature.task.repository;

import com.example.project_management_backend.feature.task.dto.AssigneeCount;
import com.example.project_management_backend.feature.task.dto.TaskStatusCount;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.enums.TaskPriority;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskRepository extends JpaRepository<Task, Long> {

    /** Open tasks before today are overdue; from today up to and including :soon they are due soon. */
    String COUNTS = "select new com.example.project_management_backend.feature.task.dto.TaskStatusCount("
            + "t.status, count(t), "
            + "sum(case when t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "and t.dueDate < :today then 1 else 0 end), "
            + "sum(case when t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "and t.dueDate between :today and :soon then 1 else 0 end)) "
            + "from Task t ";

    @EntityGraph(attributePaths = {"project", "assignee", "createdBy"})
    @Query("select t from Task t where t.id = :id")
    Optional<Task> findWithDetailsById(@Param("id") Long id);

    /** @param pattern see SearchText */
    @EntityGraph(attributePaths = {"project", "assignee", "createdBy"})
    @Query("select t from Task t where t.project.id = :projectId "
            + "and (:status is null or t.status = :status) "
            + "and (:priority is null or t.priority = :priority) "
            + "and (:assigneeId is null or t.assignee.id = :assigneeId) "
            + "and (lower(t.title) like :pattern escape '!' or lower(t.description) like :pattern escape '!') "
            + "order by t.createdAt desc, t.id desc")
    Page<Task> search(@Param("projectId") Long projectId, @Param("status") TaskStatus status,
            @Param("priority") TaskPriority priority, @Param("assigneeId") Long assigneeId,
            @Param("pattern") String pattern, Pageable pageable);

    /** Leaves out archived projects and projects the user can no longer open. */
    @EntityGraph(attributePaths = {"project", "assignee", "createdBy"})
    @Query("select t from Task t where t.assignee.id = :userId and t.project.archived = false "
            + "and (:viewAll = true or t.project.owner.id = :userId "
            + "or exists (select m.id from ProjectMember m where m.project = t.project and m.user.id = :userId)) "
            + "and (:status is null or t.status = :status) "
            + "order by t.dueDate asc nulls last, t.id desc")
    Page<Task> findAssignedTo(@Param("userId") Long userId, @Param("viewAll") boolean viewAll,
            @Param("status") TaskStatus status, Pageable pageable);

    /** Finished tasks keep their assignee as a record of who did the work. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Task t set t.assignee = null, t.updatedAt = :now where t.project.id = :projectId "
            + "and t.assignee.id = :userId "
            + "and t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE")
    int unassignOpenTasks(@Param("projectId") Long projectId, @Param("userId") Long userId, @Param("now") Instant now);

    /**
     * Counts tasks of active projects the user can open.
     *
     * @param assigneeId null for the tasks of everybody
     */
    @Query(COUNTS + "where t.project.archived = false "
            + "and (:viewAll = true or t.project.owner.id = :userId "
            + "or exists (select m.id from ProjectMember m where m.project = t.project and m.user.id = :userId)) "
            + "and (:assigneeId is null or t.assignee.id = :assigneeId) "
            + "group by t.status")
    List<TaskStatusCount> countVisible(@Param("viewAll") boolean viewAll, @Param("userId") Long userId,
            @Param("assigneeId") Long assigneeId, @Param("today") LocalDate today, @Param("soon") LocalDate soon);

    @Query(COUNTS + "where t.project.id = :projectId group by t.status")
    List<TaskStatusCount> countInProject(@Param("projectId") Long projectId,
            @Param("today") LocalDate today, @Param("soon") LocalDate soon);

    @Query("select new com.example.project_management_backend.feature.task.dto.AssigneeCount("
            + "u.id, u.fullName, u.username, count(t), "
            + "sum(case when t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "then 1 else 0 end), "
            + "sum(case when t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "and t.dueDate < :today then 1 else 0 end)) "
            + "from Task t left join t.assignee u where t.project.id = :projectId "
            + "group by u.id, u.fullName, u.username")
    List<AssigneeCount> countByAssignee(@Param("projectId") Long projectId, @Param("today") LocalDate today);
}
