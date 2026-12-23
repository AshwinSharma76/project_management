package com.example.project_management_backend.feature.user.repository;

import com.example.project_management_backend.feature.user.entity.User;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    @EntityGraph(attributePaths = {"role", "role.permissions"})
    @Query("select u from User u where u.id = :id")
    Optional<User> findWithRoleById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"role", "role.permissions"})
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
    @EntityGraph(attributePaths = "role")
    @Query("select u from User u where u.role.level > :level "
            + "and (:roleId is null or u.role.id = :roleId) "
            + "and (:active is null or u.active = :active) "
            + "and (lower(u.fullName) like :pattern escape '!' or lower(u.username) like :pattern escape '!' "
            + "or lower(u.email) like :pattern escape '!')")
    Page<User> search(@Param("level") int level, @Param("roleId") Long roleId, @Param("active") Boolean active,
            @Param("pattern") String pattern, Pageable pageable);

    boolean existsByRoleId(Long roleId);
}
