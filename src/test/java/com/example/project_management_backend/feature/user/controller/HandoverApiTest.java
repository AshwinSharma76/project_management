package com.example.project_management_backend.feature.user.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.mail.MailService;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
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
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class HandoverApiTest {

    private static final Set<String> ALL = Set.of("USER_STATUS", "USER_UPDATE", "TASK_UPDATE", "PROJECT_UPDATE");

    @MockitoBean MailService mail; // not set up, whatever the properties say
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;
    @Autowired TaskRepository tasks;
    @MockitoBean CurrentActorProvider actorProvider;

    User boss;
    User leaving;
    User next;
    User worker;
    Project own;
    Project other;
    Task task;

    @BeforeEach
    void setUp() {
        Role middle = roles.saveAndFlush(new Role("Test Ho Middle", null, 30));
        boss = user("boss", roles.saveAndFlush(new Role("Test Ho High", null, 20)));
        leaving = user("leaving", middle);
        next = user("next", middle);
        worker = user("worker", roles.saveAndFlush(new Role("Test Ho Low", null, 40)));
        worker.changeManager(leaving);
        users.saveAndFlush(worker);
        own = project("Zq Own", leaving);
        other = project("Zq Other", boss);
        members.saveAndFlush(new ProjectMember(other, leaving));
        members.saveAndFlush(new ProjectMember(other, next, ProjectRole.VIEWER));
        task = task(own, TaskStatus.TODO);
        task(other, TaskStatus.IN_REVIEW);
        task(other, TaskStatus.DONE);
        Project archived = project("Zq Old", leaving);
        task(archived, TaskStatus.TODO);
        archived.setArchived(true);
        projects.saveAndFlush(archived);
        actWith(ALL);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private Project project(String name, User owner) {
        return projects.saveAndFlush(new Project(name, null, owner, null, null, ProjectStatus.ACTIVE));
    }

    private Task task(Project project, TaskStatus status) {
        Task created = new Task(project, boss, "Zq " + status, null, TaskPriority.LOW, leaving, null);
        created.changeStatus(status);
        return tasks.saveAndFlush(created);
    }

    private void actWith(Set<String> permissions) {
        when(actorProvider.current()).thenReturn(new Actor(boss.getId(), 20, permissions));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private String url(String path) {
        return "/api/v1/users/" + leaving.getId() + path;
    }

    private ResultActions handOver(Map<String, Long> body) throws Exception {
        return send(post(url("/handover")), body);
    }

    @Test
    void showsWhatIsLeftAndRefusesToDeactivateUntilItIsHandedOver() throws Exception {
        mvc.perform(get(url("/handover"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nothingLeft").value(false))
                .andExpect(jsonPath("$.data.openTasks").value(2))
                .andExpect(jsonPath("$.data.projects[*].name", contains("Zq Own")))
                .andExpect(jsonPath("$.data.team[*].fullName", contains("Zq worker")));
        send(patch(url("/status")), Map.of("active", false)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("tasks: 2, projects: 1, people in the team: 1")));

        handOver(Map.of("tasksTo", next.getId(), "projectsTo", boss.getId(), "teamTo", next.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nothingLeft").value(true));
        assertThat(task.isAssignedTo(next.getId())).isTrue();
        assertThat(own.isOwnedBy(boss.getId())).isTrue();
        assertThat(worker.getManager()).isEqualTo(next);
        assertThat(members.findRole(own.getId(), next.getId())).contains(ProjectRole.MEMBER);
        assertThat(members.findRole(other.getId(), next.getId())).contains(ProjectRole.MEMBER);
        send(patch(url("/status")), Map.of("active", false)).andExpect(status().isOk());
    }

    @Test
    void openWorkCanBeIgnored() throws Exception {
        send(patch(url("/status")), Map.of("active", false, "ignoreOpenWork", true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
        // Handing over is still possible afterwards
        handOver(Map.of("tasksTo", next.getId())).andExpect(jsonPath("$.data.openTasks").value(0));
    }

    @Test
    void tasksStayWhenOnlyTheProjectIsHandedOver() throws Exception {
        handOver(Map.of("projectsTo", next.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.openTasks").value(2)).andExpect(jsonPath("$.data.projects").isEmpty());
        assertThat(members.findRole(own.getId(), leaving.getId())).contains(ProjectRole.MEMBER);
    }

    @Test
    void refusesUnsuitableSuccessors() throws Exception {
        handOver(Map.of()).andExpect(status().isBadRequest());
        handOver(Map.of("tasksTo", leaving.getId())).andExpect(status().isBadRequest());
        handOver(Map.of("tasksTo", -1L)).andExpect(status().isNotFound());
        handOver(Map.of("teamTo", worker.getId())).andExpect(status().isConflict());
        User peer = user("peer", boss.getRole());
        handOver(Map.of("projectsTo", peer.getId())).andExpect(status().isForbidden());
        next.setActive(false);
        users.saveAndFlush(next);
        handOver(Map.of("tasksTo", next.getId())).andExpect(status().isConflict());
    }

    @Test
    void needsAuthorityAndThePermissionForEveryPart() throws Exception {
        actWith(Set.of("USER_STATUS"));
        for (String part : List.of("tasksTo", "projectsTo", "teamTo")) {
            handOver(Map.of(part, next.getId())).andExpect(status().isForbidden());
        }
        actWith(Set.of("USER_VIEW"));
        mvc.perform(get(url("/handover"))).andExpect(status().isForbidden());
        when(actorProvider.current()).thenReturn(new Actor(next.getId(), 30, ALL));
        mvc.perform(get(url("/handover"))).andExpect(status().isForbidden());
        handOver(Map.of("tasksTo", next.getId())).andExpect(status().isForbidden());
    }
}
