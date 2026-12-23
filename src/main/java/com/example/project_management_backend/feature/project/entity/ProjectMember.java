package com.example.project_management_backend.feature.project.entity;

import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "project_members")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProjectMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProjectRole memberRole;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant addedAt;

    public ProjectMember(Project project, User user) {
        this(project, user, ProjectRole.MEMBER);
    }

    /** @param memberRole not OWNER */
    public ProjectMember(Project project, User user, ProjectRole memberRole) {
        this.project = project;
        this.user = user;
        this.memberRole = memberRole;
    }

    public void changeRole(ProjectRole memberRole) {
        this.memberRole = memberRole;
    }
}
