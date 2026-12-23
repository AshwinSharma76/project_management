package com.example.project_management_backend.feature.task.repository;

import com.example.project_management_backend.feature.task.dto.AssigneeCount;
import com.example.project_management_backend.feature.task.dto.ProjectTaskCount;
import com.example.project_management_backend.feature.task.dto.TaskStatusCount;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.enums.TaskPriority;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    @EntityGraph(attributePaths = {"project", "assignee", "createdBy", "milestone"})
    @Query("select t from Task t where t.id = :id")
    Optional<Task> findWithDetailsById(@Param("id") Long id);

    /** @param pattern see SearchText */
    @EntityGraph(attributePaths = {"project", "assignee", "createdBy", "milestone"})
    @Query("select t from Task t left join t.assignee a where t.project.id = :projectId "
            + "and (:status is null or t.status = :status) "
            + "and (:priority is null or t.priority = :priority) "
            + "and (:assigneeId is null or a.id = :assigneeId) "
            + "and (:milestoneId is null or t.milestone.id = :milestoneId) "
            + "and (lower(t.title) like :pattern escape '!' or lower(t.description) like :pattern escape '!')")
    Page<Task> search(@Param("projectId") Long projectId, @Param("status") TaskStatus status,
            @Param("priority") TaskPriority priority, @Param("assigneeId") Long assigneeId,
            @Param("milestoneId") Long milestoneId,
            @Param("pattern") String pattern, Pageable pageable);

    List<Task> findByProjectIdOrderByIdAsc(Long projectId);

    @EntityGraph(attributePaths = {"project", "assignee"})
    List<Task> findWithAssigneeByIdIn(Collection<Long> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Task t set t.milestone = null where t.milestone.id = :milestoneId")
    int clearMilestone(@Param("milestoneId") Long milestoneId);

    /** Leaves out archived projects and projects the user can no longer open. */
    @EntityGraph(attributePaths = {"project", "assignee", "createdBy", "milestone"})
    @Query("select t from Task t join t.project p where t.assignee.id = :userId and p.archived = false "
            + "and (:viewAll = true or p.owner.id = :userId "
            + "or exists (select m.id from ProjectMember m where m.project = p and m.user.id = :userId)) "
            + "and (:status is null or t.status = :status) and (:priority is null or t.priority = :priority) "
            + "and (lower(t.title) like :pattern escape '!' or lower(t.description) like :pattern escape '!' "
            + "or lower(p.name) like :pattern escape '!')")
    Page<Task> findAssignedTo(@Param("userId") Long userId, @Param("viewAll") boolean viewAll,
            @Param("status") TaskStatus status, @Param("priority") TaskPriority priority,
            @Param("pattern") String pattern, Pageable pageable);

    /** Open tasks due in this time, without archived projects and projects the viewer cannot open. */
    @EntityGraph(attributePaths = "project")
    @Query("select t from Task t where t.assignee.id = :assigneeId and t.dueDate between :from and :to "
            + "and t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "and t.project.archived = false and (:viewAll = true or t.project.owner.id = :viewerId "
            + "or exists (select m.id from ProjectMember m where m.project = t.project and m.user.id = :viewerId)) "
            + "order by t.dueDate, t.id")
    List<Task> findDueBetween(@Param("assigneeId") Long assigneeId, @Param("from") LocalDate from,
            @Param("to") LocalDate to, @Param("viewAll") boolean viewAll, @Param("viewerId") Long viewerId);

    /** Locked, because the caller is about to take them away from the user. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Task t where t.project.id = :projectId and t.assignee.id = :userId "
            + "and t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "order by t.id")
    List<Task> findOpenAndLock(@Param("projectId") Long projectId, @Param("userId") Long userId);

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

    /** In all projects that are not archived. Urgent ones first. */
    @Query("select t from Task t where t.assignee.id = :userId "
            + "and t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "and t.project.id in (select p.id from Project p where p.archived = false) "
            + "order by t.dueDate nulls last, t.id")
    List<Task> findOpenOfUser(@Param("userId") Long userId);

    /** Projects without an open task of the user are left out. */
    @Query("select new com.example.project_management_backend.feature.task.dto.ProjectTaskCount("
            + "t.project.id, count(t)) from Task t where t.assignee.id = :userId and t.project.id in :projectIds "
            + "and t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "group by t.project.id")
    List<ProjectTaskCount> countOpen(@Param("userId") Long userId, @Param("projectIds") Collection<Long> projectIds);

    @Query(COUNTS + "where t.project.id = :projectId group by t.status")
    List<TaskStatusCount> countInProject(@Param("projectId") Long projectId,
            @Param("today") LocalDate today, @Param("soon") LocalDate soon);

    @Query("select new com.example.project_management_backend.feature.task.dto.AssigneeCount("
            + "u.id, u.fullName, case when r.level = 1 then null else u.username end, count(t), "
            + "sum(case when t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "then 1 else 0 end), "
            + "sum(case when t.status <> com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "and t.dueDate < :today then 1 else 0 end)) "
            + "from Task t left join t.assignee u left join u.role r where t.project.id = :projectId "
            + "group by u.id, u.fullName, u.username, r.level")
    List<AssigneeCount> countByAssignee(@Param("projectId") Long projectId, @Param("today") LocalDate today);
}
