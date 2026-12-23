package com.example.project_management_backend.feature.user.controller;

import static org.hamcrest.Matchers.contains;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.department.entity.Department;
import com.example.project_management_backend.feature.department.repository.DepartmentRepository;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.enums.TaskPriority;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class ProfileApiTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired DepartmentRepository departments;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;
    @Autowired TaskRepository tasks;
    @MockitoBean CurrentActorProvider actorProvider;

    User boss;
    User worker;

    @BeforeEach
    void setUp() {
        boss = user("boss", roles.saveAndFlush(new Role("Test Pf High", null, 30)));
        worker = user("worker", roles.saveAndFlush(new Role("Test Pf Low", null, 40)));
        worker.changeEmployment(departments.saveAndFlush(new Department("Zq Dep")), boss,
                LocalDate.of(2025, 4, 1));
        users.saveAndFlush(worker);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private Project project(String name, User owner) {
        return projects.saveAndFlush(new Project(name, null, owner, null, null, ProjectStatus.ACTIVE));
    }

    private ResultActions profileOf(User user, String... permissions) throws Exception {
        when(actorProvider.current())
                .thenReturn(new Actor(user.getId(), user.getRole().getLevel(), Set.of(permissions)));
        return mvc.perform(get("/api/v1/users/me/profile")).andExpect(status().isOk());
    }

    @Test
    void showsDetailsManagerAndTeam() throws Exception {
        User left = user("gone", worker.getRole());
        left.changeEmployment(null, boss, null);
        left.setActive(false);
        users.saveAndFlush(left);
        profileOf(worker).andExpect(jsonPath("$.data.email").value("zq.worker@example.com"))
                .andExpect(jsonPath("$.data.role.name").value("Test Pf Low"))
                .andExpect(jsonPath("$.data.department.name").value("Zq Dep"))
                .andExpect(jsonPath("$.data.manager.fullName").value("Zq boss"))
                .andExpect(jsonPath("$.data.joiningDate").value("2025-04-01"))
                .andExpect(jsonPath("$.data.shift.startTime").isNotEmpty())
                .andExpect(jsonPath("$.data.team").isEmpty())
                .andExpect(jsonPath("$.data.projects").isEmpty())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
        profileOf(boss).andExpect(jsonPath("$.data.manager").isEmpty())
                .andExpect(jsonPath("$.data.team[*].fullName", contains("Zq worker")));
    }

    @Test
    void showsOwnProjectsWithRoleAndOpenTasks() throws Exception {
        Project led = project("Zq B", boss);
        members.saveAndFlush(new ProjectMember(led, worker, ProjectRole.LEAD));
        project("Zq A", worker);
        project("Zq Foreign", boss);
        Project archived = project("Zq Old", worker);
        archived.setArchived(true);
        projects.saveAndFlush(archived);
        task(led, TaskStatus.TODO);
        task(led, TaskStatus.IN_PROGRESS);
        task(led, TaskStatus.DONE);
        profileOf(worker, "PROJECT_VIEW", "PROJECT_VIEW_ALL", "TASK_VIEW")
                .andExpect(jsonPath("$.data.projects[*].name", contains("Zq A", "Zq B")))
                .andExpect(jsonPath("$.data.projects[*].myRole", contains("OWNER", "LEAD")))
                .andExpect(jsonPath("$.data.projects[*].openTasks", contains(0, 2)))
                .andExpect(jsonPath("$.data.projects[1].owner.fullName").value("Zq boss"));
        profileOf(worker, "PROJECT_VIEW").andExpect(jsonPath("$.data.projects[1].openTasks").isEmpty());
        profileOf(worker).andExpect(jsonPath("$.data.projects").isEmpty());
    }

    private void task(Project project, TaskStatus status) {
        Task task = new Task(project, boss, "Zq", null, TaskPriority.LOW, worker, null);
        task.changeStatus(status);
        tasks.saveAndFlush(task);
    }
}
