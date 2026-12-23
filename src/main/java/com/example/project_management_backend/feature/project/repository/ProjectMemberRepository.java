package com.example.project_management_backend.feature.project.repository;

import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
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

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, Long> {

    boolean existsByProjectIdAndUserId(Long projectId, Long userId);

    @Query("select m.memberRole from ProjectMember m where m.project.id = :projectId and m.user.id = :userId")
    Optional<ProjectRole> findRole(@Param("projectId") Long projectId, @Param("userId") Long userId);

    List<ProjectMember> findByUserIdAndProjectIdIn(Long userId, Collection<Long> projectIds);

    /** Waits for tasks that are just being assigned to the member. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from ProjectMember m where m.project.id = :projectId and m.user.id = :userId")
    Optional<ProjectMember> findForChange(@Param("projectId") Long projectId, @Param("userId") Long userId);

    @EntityGraph(attributePaths = {"user", "user.role"})
    Optional<ProjectMember> findByProjectIdAndUserId(Long projectId, Long userId);

    @EntityGraph(attributePaths = {"user", "user.role"})
    List<ProjectMember> findByProjectIdOrderByUserFullNameAscIdAsc(Long projectId);

    /** @param pattern see SearchText. Not for emails and the login of the administrator, which members do not see. */
    @EntityGraph(attributePaths = {"user", "user.role"})
    @Query("select m from ProjectMember m join m.user u where m.project.id = :projectId "
            + "and (lower(u.fullName) like :pattern escape '!' "
            + "or u.role.level > 1 and lower(u.username) like :pattern escape '!')")
    Page<ProjectMember> search(@Param("projectId") Long projectId, @Param("pattern") String pattern,
            Pageable pageable);

    /** Keeps the member in the team until the caller's transaction ends; a removal waits for it. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select m from ProjectMember m where m.project.id = :projectId and m.user.id = :userId")
    Optional<ProjectMember> findAndLock(@Param("projectId") Long projectId, @Param("userId") Long userId);
}
