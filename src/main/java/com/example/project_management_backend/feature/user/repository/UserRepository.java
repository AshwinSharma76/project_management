package com.example.project_management_backend.feature.user.repository;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.feature.user.entity.User;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    @EntityGraph(attributePaths = {"role", "role.permissions", "access"})
    @Query("select u from User u where u.id = :id")
    Optional<User> findWithRoleById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"role", "role.permissions", "access"})
    List<User> findWithRoleByIdIn(Collection<Long> ids);

    @EntityGraph(attributePaths = {"role", "role.permissions", "access"})
    @Query("select u from User u where lower(u.username) = lower(:login) or lower(u.email) = lower(:login)")
    Optional<User> findByUsernameOrEmail(@Param("login") String login);

    /**
     * Login accepts a username or an email, so a name must not match anybody else's username or email.
     *
     * @param exceptId the user being edited, or -1
     */
    @Query("select count(u) > 0 from User u "
            + "where (lower(u.username) = lower(:login) or lower(u.email) = lower(:login)) and u.id <> :exceptId")
    boolean isLoginTaken(@Param("login") String login, @Param("exceptId") long exceptId);

    /** @param pattern lower-case LIKE pattern with ! as escape character */
    @EntityGraph(attributePaths = {"role", "department", "manager", "shift"})
    @Query("select u from User u join u.role r left join u.department d left join u.manager m where r.level > :level "
            + "and (:roleId is null or r.id = :roleId) "
            + "and (:departmentId is null or d.id = :departmentId) "
            + "and (:active is null or u.active = :active) "
            + "and (lower(u.fullName) like :pattern escape '!' or lower(u.username) like :pattern escape '!' "
            + "or lower(u.email) like :pattern escape '!')")
    Page<User> search(@Param("level") int level, @Param("roleId") Long roleId,
            @Param("departmentId") Long departmentId, @Param("active") Boolean active,
            @Param("pattern") String pattern, Pageable pageable);

    /** @param departmentId null for all departments */
    @EntityGraph(attributePaths = {"role", "shift"})
    @Query("select u from User u join u.role r left join u.department d where u.active = true and r.level > :level "
            + "and (:departmentId is null or d.id = :departmentId) order by lower(u.fullName), u.id")
    List<User> findActiveBelow(@Param("level") int level, @Param("departmentId") Long departmentId);

    @EntityGraph(attributePaths = {"role", "shift"})
    List<User> findWithShiftByIdIn(Collection<Long> ids);

    /** Who reports to this manager. */
    List<User> findByManagerIdAndActiveTrueOrderByFullNameAscIdAsc(Long managerId);

    boolean existsByRoleId(Long roleId);

    boolean existsByDepartmentId(Long departmentId);

    /** Whether anybody above this level can use the system. */
    @Query("select count(u) > 0 from User u where u.active = true and u.role.active = true and u.role.level < :level")
    boolean existsActiveAbove(@Param("level") int level);

    boolean existsByShiftId(Long shiftId);

    @EntityGraph(attributePaths = {"role", "role.permissions", "access"})
    @Query("select u from User u where u.active = true and u.role.active = true and u.role.level < :level")
    List<User> findActiveAbove(@Param("level") int level);

    /** Active users above this level who have both permissions. */
    default List<User> findAboveWithPermissions(int level, String first, String second) {
        return findActiveAbove(level).stream()
                .filter(u -> Actor.from(u).permissions().containsAll(Set.of(first, second))).toList();
    }

    /** Everybody active, except yourself and the administrator. */
    @Query("select u from User u where u.active = true and u.role.active = true and u.role.level > 1 "
            + "and u.id <> :userId and (lower(u.fullName) like :pattern escape '!' "
            + "or lower(u.username) like :pattern escape '!') order by lower(u.fullName), u.id")
    Page<User> findChatPartners(@Param("userId") Long userId, @Param("pattern") String pattern, Pageable pageable);

    /** Those of these users whose name matches. */
    @EntityGraph(attributePaths = "role")
    @Query("select u from User u where u.id in :ids and lower(u.fullName) like :pattern escape '!' "
            + "order by lower(u.fullName), u.id")
    Page<User> findNamed(@Param("ids") Collection<Long> ids, @Param("pattern") String pattern, Pageable pageable);

    /** Owner and members of a project whose name matches. */
    @EntityGraph(attributePaths = "role")
    @Query("select u from User u where (exists (select p.id from Project p where p.id = :projectId and p.owner = u) "
            + "or exists (select m.id from ProjectMember m where m.project.id = :projectId and m.user = u)) "
            + "and lower(u.fullName) like :pattern escape '!' order by lower(u.fullName), u.id")
    Page<User> findTeam(@Param("projectId") Long projectId, @Param("pattern") String pattern, Pageable pageable);

    /** Makes a parallel change of the same user wait. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u.id from User u where u.id = :id")
    Optional<Long> lock(@Param("id") Long id);
}
