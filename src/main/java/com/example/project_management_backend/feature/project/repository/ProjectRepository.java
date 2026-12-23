package com.example.project_management_backend.feature.project.repository;

import com.example.project_management_backend.feature.project.dto.ProjectStatusCount;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    @EntityGraph(attributePaths = "owner")
    @Query("select p from Project p where p.id = :id")
    Optional<Project> findWithOwnerById(@Param("id") Long id);

    /**
     * @param viewAll false limits the result to projects the user owns or is a member of
     * @param pattern see SearchText
     */
    @EntityGraph(attributePaths = "owner")
    @Query("select p from Project p where (:viewAll = true or p.owner.id = :userId "
            + "or exists (select m.id from ProjectMember m where m.project = p and m.user.id = :userId)) "
            + "and p.archived = :archived "
            + "and (:status is null or p.status = :status) "
            + "and (:ownerId is null or p.owner.id = :ownerId) "
            + "and (lower(p.name) like :pattern escape '!' or lower(p.description) like :pattern escape '!')")
    Page<Project> search(@Param("viewAll") boolean viewAll, @Param("userId") Long userId,
            @Param("archived") boolean archived, @Param("status") ProjectStatus status,
            @Param("ownerId") Long ownerId, @Param("pattern") String pattern, Pageable pageable);

    /** Counts what {@link #search} would list, without archived projects. */
    @Query("select new com.example.project_management_backend.feature.project.dto.ProjectStatusCount("
            + "p.status, count(p)) from Project p where p.archived = false "
            + "and (:viewAll = true or p.owner.id = :userId "
            + "or exists (select m.id from ProjectMember m where m.project = p and m.user.id = :userId)) "
            + "group by p.status")
    List<ProjectStatusCount> countByStatus(@Param("viewAll") boolean viewAll, @Param("userId") Long userId);
}
