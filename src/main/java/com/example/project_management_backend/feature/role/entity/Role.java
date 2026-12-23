package com.example.project_management_backend.feature.role.entity;

import com.example.project_management_backend.feature.permission.entity.Permission;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@DynamicUpdate // saves only changed columns, so simultaneous changes do not undo each other
@Table(name = "roles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Role {

    /** Only the administrator is above everybody. Nobody can create, change or give away a role of this level. */
    private static final int ADMINISTRATOR_LEVEL = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    private String description;

    /** Lower number = higher authority. */
    @Column(nullable = false)
    private int level;

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @ManyToMany
    @JoinTable(name = "role_permissions",
            joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    public Role(String name, String description, int level) {
        update(name, description, level);
    }

    public void update(String name, String description, int level) {
        this.name = name;
        this.description = description;
        this.level = level;
    }

    public boolean isAdministrator() {
        return level == ADMINISTRATOR_LEVEL;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void setPermissions(Collection<Permission> wanted) {
        if (permissions.retainAll(wanted) | permissions.addAll(wanted)) {
            touch();
        }
    }

    public void addPermissions(Collection<Permission> added) {
        if (permissions.addAll(added)) {
            touch();
        }
    }

    public boolean removePermission(Long permissionId) {
        boolean removed = permissions.removeIf(p -> p.getId().equals(permissionId));
        if (removed) {
            touch();
        }
        return removed;
    }

    /** Hibernate does not refresh updatedAt when only the join table changes. */
    private void touch() {
        updatedAt = Instant.now();
    }
}
