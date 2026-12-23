package com.example.project_management_backend.feature.user.entity;

import com.example.project_management_backend.feature.attendance.entity.Shift;
import com.example.project_management_backend.feature.department.entity.Department;
import com.example.project_management_backend.feature.role.entity.Role;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@DynamicUpdate // saves only changed columns, so simultaneous changes do not undo each other
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, length = 50)
    private String username;

    @Column(nullable = false)
    private String email;

    /** BCrypt hash; must never be part of a response or a log line. */
    @Column(nullable = false, length = 100)
    private String passwordHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id")
    private Role role;

    /** Permission codes given to (true) or taken from (false) this user, whatever the role says. */
    @ElementCollection
    @CollectionTable(name = "user_permissions", joinColumns = @JoinColumn(name = "user_id"))
    @MapKeyColumn(name = "permission_code", length = 50)
    @Column(name = "given", nullable = false)
    private Map<String, Boolean> access = new HashMap<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department department;

    /** Decides on the leave of this user. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id")
    private User manager;

    private LocalDate joiningDate;

    /** Null for the default shift. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shift_id")
    private Shift shift;

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    public User(String fullName, String username, String email, String passwordHash, Role role) {
        this.fullName = fullName;
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public void update(String fullName, String username, String email) {
        this.fullName = fullName;
        this.username = username;
        this.email = email;
    }

    public void changeEmployment(Department department, User manager, LocalDate joiningDate) {
        this.department = department;
        this.manager = manager;
        this.joiningDate = joiningDate;
    }

    /** The login name of the administrator is nobody else's business: it is enough to lock the account. */
    public String getPublicUsername() {
        return role.isAdministrator() ? null : username;
    }

    public void changeManager(User manager) {
        this.manager = manager;
    }

    public void changeShift(Shift shift) {
        this.shift = shift;
    }

    public void changeRole(Role role) {
        this.role = role;
    }

    public void changeAccess(Map<String, Boolean> access) {
        if (!this.access.equals(access)) {
            this.access.keySet().retainAll(access.keySet());
            this.access.putAll(access);
            updatedAt = Instant.now(); // Hibernate does not refresh it when only the other table changes
        }
    }

    public void changePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    /** Both the account and its role must be active to use the system. */
    public boolean canSignIn() {
        return active && role.isActive();
    }
}
