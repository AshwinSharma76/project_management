package com.example.project_management_backend.feature.live.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.project_management_backend.feature.department.entity.Department;
import com.example.project_management_backend.feature.department.repository.DepartmentRepository;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@Transactional
class LiveAudienceTest {

    @Autowired LiveAudience audience;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PermissionRepository permissions;
    @Autowired DepartmentRepository departments;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;

    Department department;
    User admin;
    User manager;
    User member;
    User outsider;

    @BeforeEach
    void setUp() {
        department = departments.saveAndFlush(new Department("Zq IT"));
        admin = user("admin", role("Test Au Admin", 20, "PROJECT_VIEW_ALL", "PROJECT_VIEW", "TASK_VIEW", "USER_VIEW"));
        manager = user("manager", role("Test Au Manager", 30, "PROJECT_VIEW", "TASK_VIEW", "USER_VIEW"));
        Role low = role("Test Au Member", 40, "PROJECT_VIEW");
        member = user("member", low);
        outsider = user("outsider", low);
        outsider.changeEmployment(department, null, null);
        users.saveAndFlush(outsider);
    }

    private Role role(String name, int level, String... codes) {
        Role role = new Role(name, null, level);
        role.addPermissions(permissions.findAll().stream().filter(p -> List.of(codes).contains(p.getCode())).toList());
        return roles.saveAndFlush(role);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private Set<Long> hear(LiveEvent event) {
        Set<Long> all = Set.of(admin.getId(), manager.getId(), member.getId(), outsider.getId());
        return audience.find(all, List.of(event)).entrySet().stream().filter(e -> !e.getValue().isEmpty())
                .map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    @Test
    void projectChangesReachOnlyWhoCanOpenIt() {
        Project project = projects.saveAndFlush(new Project("Zq", null, manager, null, null, ProjectStatus.ACTIVE));
        members.saveAndFlush(new ProjectMember(project, member));
        assertThat(hear(LiveEvent.of(LiveResource.PROJECT, 1L).toProject(project.getId())))
                .containsExactlyInAnyOrder(admin.getId(), manager.getId(), member.getId());
        // The member has no TASK_VIEW
        assertThat(hear(LiveEvent.of(LiveResource.TASK, 1L).toProject(project.getId())))
                .containsExactlyInAnyOrder(admin.getId(), manager.getId());
    }

    @Test
    void otherAudiences() {
        LiveEvent event = LiveEvent.of(LiveResource.LEAVE, 1L);
        assertThat(hear(event)).isEmpty();
        assertThat(hear(event.toEveryone())).hasSize(4);
        assertThat(hear(event.toUsers(member.getId(), null))).containsExactly(member.getId());
        assertThat(hear(event.toDepartment(department))).containsExactly(outsider.getId());
        assertThat(hear(event.toDepartment(null))).isEmpty();
        assertThat(hear(event.toPermissionAbove("USER_VIEW", 40)))
                .containsExactlyInAnyOrder(admin.getId(), manager.getId());
        assertThat(hear(event.toPermissionAbove("USER_VIEW", 30))).containsExactly(admin.getId());
    }

    @Test
    void whoeverMayNotSignInIsLeftOut() {
        member.setActive(false);
        users.saveAndFlush(member);
        assertThat(audience.find(Set.of(member.getId(), admin.getId()), List.of())).containsOnlyKeys(admin.getId());
    }
}
