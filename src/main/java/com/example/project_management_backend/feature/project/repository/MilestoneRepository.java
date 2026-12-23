package com.example.project_management_backend.feature.project.repository;

import com.example.project_management_backend.feature.project.dto.MilestoneProgress;
import com.example.project_management_backend.feature.project.entity.Milestone;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MilestoneRepository extends JpaRepository<Milestone, Long> {

    List<Milestone> findByProjectIdOrderByIdAsc(Long projectId);

    /** @param pattern see SearchText */
    @Query("select m from Milestone m where m.project.id = :projectId "
            + "and (:completed is null or (:completed = true and m.completedAt is not null) "
            + "or (:completed = false and m.completedAt is null)) "
            + "and (lower(m.name) like :pattern escape '!' or lower(m.description) like :pattern escape '!')")
    Page<Milestone> search(@Param("projectId") Long projectId, @Param("completed") Boolean completed,
            @Param("pattern") String pattern, Pageable pageable);

    @Query("select new com.example.project_management_backend.feature.project.dto.MilestoneProgress("
            + "t.milestone.id, count(t), "
            + "sum(case when t.status = com.example.project_management_backend.feature.task.enums.TaskStatus.DONE "
            + "then 1 else 0 end)) "
            + "from Task t where t.milestone.id in :ids group by t.milestone.id")
    List<MilestoneProgress> countTasks(@Param("ids") Collection<Long> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Milestone m where m.id = :id")
    int deleteOne(@Param("id") Long id);
}
