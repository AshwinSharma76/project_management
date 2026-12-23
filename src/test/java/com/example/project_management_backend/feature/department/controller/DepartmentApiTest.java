package com.example.project_management_backend.feature.department.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class DepartmentApiTest {

    private static final String URL = "/api/v1/departments";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @MockitoBean CurrentActorProvider actorProvider;

    User admin;
    User manager;
    User member;

    @BeforeEach
    void setUp() {
        admin = user("admin", roles.saveAndFlush(new Role("Test Dp Admin", null, 20)));
        manager = user("manager", roles.saveAndFlush(new Role("Test Dp Manager", null, 30)));
        member = user("member", roles.saveAndFlush(new Role("Test Dp Member", null, 40)));
        actAs(admin, "DEPARTMENT_MANAGE", "USER_UPDATE", "USER_CREATE", "USER_VIEW");
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private void actAs(User user, String... permissions) {
        when(actorProvider.current())
                .thenReturn(new Actor(user.getId(), user.getRole().getLevel(), Set.of(permissions)));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private long create(String name) throws Exception {
        String body = send(post(URL), Map.of("name", name)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/data/id").asLong();
    }

    private ResultActions employ(User user, Map<String, Object> body) throws Exception {
        return send(put("/api/v1/users/" + user.getId() + "/employment"), body);
    }

    @Test
    void createRenameAndDeactivate() throws Exception {
        long id = create(" Zq IT ");
        send(post(URL), Map.of("name", "zq it")).andExpect(status().isConflict());
        send(post(URL), Map.of("name", " ")).andExpect(status().isBadRequest());
        send(put(URL + "/" + id), Map.of("name", "Zq HR")).andExpect(jsonPath("$.data.name").value("Zq HR"));
        employ(member, Map.of("departmentId", id)).andExpect(status().isOk());
        send(patch(URL + "/" + id + "/status"), Map.of("active", false)).andExpect(status().isConflict());
        employ(member, Map.of()).andExpect(status().isOk()).andExpect(jsonPath("$.data.department").isEmpty());
        send(patch(URL + "/" + id + "/status"), Map.of("active", false)).andExpect(status().isOk());
        employ(member, Map.of("departmentId", id)).andExpect(status().isConflict());
        actAs(member);
        mvc.perform(get(URL)).andExpect(status().isOk()).andExpect(jsonPath("$.data.items[*].name", hasItem("Zq HR")));
        send(post(URL), Map.of("name", "x")).andExpect(status().isForbidden());
    }

    @Test
    void managerMustBeAboveTheUser() throws Exception {
        employ(member, Map.of("managerId", manager.getId(), "joiningDate", "2026-07-01")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.manager.id").value(manager.getId()))
                .andExpect(jsonPath("$.data.joiningDate").value("2026-07-01"));
        employ(manager, Map.of("managerId", member.getId())).andExpect(status().isConflict());
        employ(member, Map.of("managerId", member.getId())).andExpect(status().isConflict());
        employ(member, Map.of("managerId", -1)).andExpect(status().isNotFound());
        employ(member, Map.of("joiningDate", "0001-01-01")).andExpect(status().isBadRequest());
        employ(admin, Map.of()).andExpect(status().isForbidden());
    }

    @Test
    void newUserCanHaveDepartmentAndManagerAtOnce() throws Exception {
        long id = create("Zq Sales");
        send(post("/api/v1/users"), Map.of("fullName", "Zq New", "username", "zq.new", "email", "zq.new@example.com",
                "password", "Welcome@123", "roleId", member.getRole().getId(), "departmentId", id,
                "managerId", manager.getId())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.department.name").value("Zq Sales"))
                .andExpect(jsonPath("$.data.manager.id").value(manager.getId()));
        mvc.perform(get("/api/v1/users").param("search", "zq.new"))
                .andExpect(jsonPath("$.data.items[0].department.id").value(id));
    }
}
