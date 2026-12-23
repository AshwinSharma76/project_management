package com.example.project_management_backend.feature.activity.repository;

import com.example.project_management_backend.feature.activity.entity.Activity;
import com.example.project_management_backend.feature.activity.enums.ActivityType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActivityRepository extends JpaRepository<Activity, Long> {

    /**
     * @param taskId null for the whole project
     * @param pattern see SearchText
     */
    @EntityGraph(attributePaths = {"actor", "task"})
    @Query("select a from Activity a left join a.task t where a.project.id = :projectId "
            + "and (:taskId is null or t.id = :taskId) and (:type is null or a.type = :type) "
            + "and (lower(a.actor.fullName) like :pattern escape '!' or lower(t.title) like :pattern escape '!')")
    Page<Activity> search(@Param("projectId") Long projectId, @Param("taskId") Long taskId,
            @Param("type") ActivityType type, @Param("pattern") String pattern, Pageable pageable);
}
