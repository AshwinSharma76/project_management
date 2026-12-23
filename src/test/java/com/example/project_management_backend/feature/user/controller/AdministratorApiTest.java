package com.example.project_management_backend.feature.user.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.enums.TaskPriority;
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

/** Nobody sees or changes the administrator, not even the administrator. Every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class AdministratorApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;
    @Autowired TaskRepository tasks;
    @MockitoBean CurrentActorProvider actorProvider;

    Role adminRole;
    User admin;
    User other;
    User worker;

    @BeforeEach
    void setUp() {
        adminRole = roles.saveAndFlush(new Role("Test Ad Admin", null, Role.ADMINISTRATOR_LEVEL));
        admin = user("admin", adminRole);
        other = user("other", adminRole);
        worker = user("worker", roles.saveAndFlush(new Role("Test Ad Low", null, 40)));
        worker.changeManager(admin);
        users.saveAndFlush(worker);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private void actAs(User user, Set<String> permissions) {
        when(actorProvider.current()).thenReturn(new Actor(user.getId(), user.getRole().getLevel(), permissions));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    @Test
    void theAccountCannotBeOpenedOrChanged() throws Exception {
        for (User actor : List.of(admin, other, worker)) {
            actAs(actor, PermissionCode.ALL);
            String url = "/api/v1/users/" + admin.getId();
            for (String path : List.of("", "/permissions", "/handover")) {
                mvc.perform(get(url + path)).andExpect(status().isNotFound());
            }
            send(put(url), Map.of("fullName", "Zq", "username", "zq.x", "email", "zq.x@example.com"))
                    .andExpect(status().isNotFound());
            send(put(url + "/permissions"), Map.of("given", List.of(), "taken", List.of(1)))
                    .andExpect(status().isNotFound());
            send(put(url + "/employment"), Map.of()).andExpect(status().isNotFound());
            send(patch(url + "/role"), Map.of("roleId", worker.getRole().getId())).andExpect(status().isNotFound());
            send(patch(url + "/status"), Map.of("active", false)).andExpect(status().isNotFound());
            send(patch(url + "/password"), Map.of("newPassword", "NewPass@123")).andExpect(status().isNotFound());
            send(post(url + "/handover"), Map.of("tasksTo", worker.getId())).andExpect(status().isNotFound());
        }
    }

    @Test
    void theRoleCannotBeOpenedChangedOrGiven() throws Exception {
        actAs(admin, PermissionCode.ALL);
        String url = "/api/v1/roles/" + adminRole.getId();
        mvc.perform(get(url)).andExpect(status().isNotFound());
        mvc.perform(get(url + "/permissions")).andExpect(status().isNotFound());
        send(put(url), Map.of("name", "Zq", "level", 5)).andExpect(status().isNotFound());
        send(put(url + "/permissions"), Map.of("permissionIds", List.of())).andExpect(status().isNotFound());
        send(post(url + "/permissions"), Map.of("permissionIds", List.of(1))).andExpect(status().isNotFound());
        mvc.perform(delete(url + "/permissions/1")).andExpect(status().isNotFound());
        send(patch(url + "/status"), Map.of("active", false)).andExpect(status().isNotFound());
        mvc.perform(delete(url)).andExpect(status().isNotFound());
        send(patch("/api/v1/users/" + worker.getId() + "/role"), Map.of("roleId", adminRole.getId()))
                .andExpect(status().isNotFound());
        send(post("/api/v1/roles"), Map.of("name", "Zq second", "level", 1)).andExpect(status().isForbidden());
    }

    @Test
    void listsLeaveTheAdministratorOut() throws Exception {
        actAs(admin, PermissionCode.ALL);
        mvc.perform(get("/api/v1/users?size=100")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].role.level", everyItem(greaterThan(1))));
        mvc.perform(get("/api/v1/roles?size=100")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].level", everyItem(greaterThan(1))));
    }

    @Test
    void othersSeeTheNameButNotTheLogin() throws Exception {
        Project project = projects.saveAndFlush(
                new Project("Zq Ad", null, admin, null, null, ProjectStatus.ACTIVE));
        members.saveAndFlush(new ProjectMember(project, worker));
        tasks.saveAndFlush(new Task(project, admin, "Zq", null, TaskPriority.LOW, admin, null));
        actAs(worker, Set.of("PROJECT_VIEW", "TASK_VIEW"));
        mvc.perform(get("/api/v1/projects/" + project.getId() + "/summary")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Zq admin")))
                .andExpect(content().string(not(containsString("zq.admin"))));
        mvc.perform(get("/api/v1/projects/" + project.getId() + "/tasks")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("zq.admin"))));
        mvc.perform(get("/api/v1/users/me/profile")).andExpect(jsonPath("$.data.manager.fullName").value("Zq admin"))
                .andExpect(jsonPath("$.data.manager.username").isEmpty());
        mvc.perform(get("/api/v1/projects/" + project.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.owner.fullName").value("Zq admin"))
                .andExpect(jsonPath("$.data.owner.username").isEmpty());
        mvc.perform(get("/api/v1/projects/" + project.getId() + "/members"))
                .andExpect(jsonPath("$.data.items[0].username").value("zq.worker"));
        actAs(admin, Set.of());
        mvc.perform(get("/api/v1/auth/me")).andExpect(jsonPath("$.data.username").value("zq.admin"));
    }
}
