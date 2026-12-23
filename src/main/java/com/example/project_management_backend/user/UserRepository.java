package com.example.project_management_backend.user;

import java.util.Optional;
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

    boolean existsByRoleId(Long roleId);
}
