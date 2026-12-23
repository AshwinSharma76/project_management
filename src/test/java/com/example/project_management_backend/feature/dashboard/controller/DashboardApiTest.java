package com.example.project_management_backend.feature.dashboard.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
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
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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
class DashboardApiTest {

    private static final Set<String> VIEW = Set.of("PROJECT_VIEW", "TASK_VIEW");

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;
    @Autowired TaskRepository tasks;
    @Value("${app.time-zone}") ZoneId zone;
    @MockitoBean CurrentActorProvider actorProvider;

    User owner;
    User member;
    User outsider;
    Project project;
    Project archived;

    @BeforeEach
    void setUp() {
        Role role = roles.saveAndFlush(new Role("Test Da Role", null, 4));
        owner = user("owner", role);
        member = user("member", role);
        outsider = user("outsider", role);
        project = project(owner, ProjectStatus.ACTIVE);
        project(outsider, ProjectStatus.PLANNED);
        members.saveAndFlush(new ProjectMember(project, member));
        LocalDate today = LocalDate.now(zone);
        task(project, member, TaskStatus.TODO, today.minusDays(1));
        task(project, member, TaskStatus.IN_PROGRESS, today);
        task(project, owner, TaskStatus.IN_REVIEW, today.plusDays(7));
        task(project, null, TaskStatus.TODO, today.plusDays(8));
        task(project, null, TaskStatus.TODO, null);
        task(project, member, TaskStatus.DONE, today.minusDays(5));

        archived = project(owner, ProjectStatus.ACTIVE);
        members.saveAndFlush(new ProjectMember(archived, member));
        task(archived, member, TaskStatus.TODO, today.minusDays(1));
        archived.setArchived(true);
        projects.saveAndFlush(archived);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private Project project(User owner, ProjectStatus status) {
        return projects.saveAndFlush(new Project("Zq Project", null, owner, null, null, status));
    }

    private void task(Project project, User assignee, TaskStatus status, LocalDate due) {
        Task task = new Task(project, owner, "Zq", null, TaskPriority.LOW, assignee, due);
        task.changeStatus(status);
        tasks.saveAndFlush(task);
    }

    private ResultActions as(User user, Set<String> permissions, String path) throws Exception {
        when(actorProvider.current()).thenReturn(new Actor(user.getId(), user.getRole().getLevel(), permissions));
        return mvc.perform(get(path));
    }

    private static String summary(Project project) {
        return "/api/v1/projects/" + project.getId() + "/summary";
    }

    @Test
    void countsProjectsAllTasksAndMyTasks() throws Exception {
        as(member, VIEW, "/api/v1/dashboard").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projects.total").value(1))
                .andExpect(jsonPath("$.data.projects.byStatus.ACTIVE").value(1))
                .andExpect(jsonPath("$.data.projects.byStatus.PLANNED").value(0))
                .andExpect(jsonPath("$.data.tasks.total").value(6))
                .andExpect(jsonPath("$.data.tasks.open").value(5))
                .andExpect(jsonPath("$.data.tasks.overdue").value(1))
                .andExpect(jsonPath("$.data.tasks.dueSoon").value(2))
                .andExpect(jsonPath("$.data.tasks.byStatus.TODO").value(3))
                .andExpect(jsonPath("$.data.myTasks.total").value(3))
                .andExpect(jsonPath("$.data.myTasks.open").value(2))
                .andExpect(jsonPath("$.data.myTasks.overdue").value(1))
                .andExpect(jsonPath("$.data.myTasks.dueSoon").value(1))
                .andExpect(jsonPath("$.data.myTasks.byStatus.IN_REVIEW").value(0));
    }

    @Test
    void otherPeoplesProjectsAreNotCounted() throws Exception {
        as(outsider, VIEW, "/api/v1/dashboard")
                .andExpect(jsonPath("$.data.projects.total").value(1))
                .andExpect(jsonPath("$.data.tasks.total").value(0))
                .andExpect(jsonPath("$.data.tasks.overdue").value(0));
    }

    @Test
    void missingPermissionsEmptyTheSectionInsteadOfFailing() throws Exception {
        as(owner, Set.of("PROJECT_VIEW"), "/api/v1/dashboard").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projects.total").value(1))
                .andExpect(jsonPath("$.data.tasks").isEmpty())
                .andExpect(jsonPath("$.data.myTasks").isEmpty());
        as(owner, Set.of(), "/api/v1/dashboard").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projects").isEmpty());
    }

    @Test
    void summaryShowsProgressAndWorkload() throws Exception {
        as(member, VIEW, summary(project)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.progressPercent").value(16))
                .andExpect(jsonPath("$.data.tasks.total").value(6))
                .andExpect(jsonPath("$.data.workload", hasSize(3)))
                .andExpect(jsonPath("$.data.workload[0].assignee").isEmpty())
                .andExpect(jsonPath("$.data.workload[0].open").value(2))
                .andExpect(jsonPath("$.data.workload[1].assignee.id").value(member.getId()))
                .andExpect(jsonPath("$.data.workload[1].total").value(3))
                .andExpect(jsonPath("$.data.workload[1].open").value(2))
                .andExpect(jsonPath("$.data.workload[1].overdue").value(1))
                .andExpect(jsonPath("$.data.workload[2].assignee.id").value(owner.getId()));
        as(owner, VIEW, summary(archived)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.archived").value(true));
    }

    @Test
    void summaryOfAProjectWithoutTasks() throws Exception {
        as(outsider, VIEW, summary(project(outsider, ProjectStatus.PLANNED))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.progressPercent").value(0))
                .andExpect(jsonPath("$.data.workload", hasSize(0)));
    }

    @Test
    void summaryNeedsAccessAndPermission() throws Exception {
        as(outsider, VIEW, summary(project)).andExpect(status().isForbidden());
        as(owner, Set.of("PROJECT_VIEW"), summary(project)).andExpect(status().isForbidden());
        as(owner, VIEW, "/api/v1/projects/-1/summary").andExpect(status().isNotFound());
    }
}
