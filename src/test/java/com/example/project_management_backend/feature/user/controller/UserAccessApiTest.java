package com.example.project_management_backend.feature.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.permission.entity.Permission;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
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
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. Permissions are the real ones. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class UserAccessApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PermissionRepository permissions;
    @MockitoBean CurrentActorProvider actorProvider;

    User admin;
    User lead;
    User worker;

    @BeforeEach
    void setUp() {
        admin = user("admin", new Role("Test Ac Admin", null, 1));
        Role leads = new Role("Test Ac Lead", null, 900);
        leads.addPermissions(find("USER_VIEW", "USER_ACCESS_MANAGE", "LEAVE_APPROVE"));
        lead = user("lead", leads);
        Role workers = new Role("Test Ac Worker", null, 901);
        workers.addPermissions(find("PROJECT_VIEW", "TASK_VIEW"));
        worker = user("worker", workers);
        actAs(admin);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x",
                roles.saveAndFlush(role)));
    }

    private void actAs(User user) {
        when(actorProvider.current()).thenReturn(Actor.from(user));
    }

    private List<Permission> find(String... codes) {
        return permissions.findAll().stream().filter(p -> Set.of(codes).contains(p.getCode())).toList();
    }

    private List<Long> ids(String... codes) {
        return find(codes).stream().map(Permission::getId).toList();
    }

    private ResultActions set(User user, List<Long> given, List<Long> taken) throws Exception {
        return mvc.perform(put("/api/v1/users/" + user.getId() + "/permissions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("given", given, "taken", taken))));
    }

    @Test
    void theAdministratorHasEveryPermissionWithoutAnyInTheRole() {
        assertThat(admin.getRole().getPermissions()).isEmpty();
        assertThat(Actor.from(admin).permissions()).containsExactlyInAnyOrderElementsOf(
                permissions.findAll().stream().map(Permission::getCode).toList());
    }

    @Test
    void givesAndTakesPermissionsOfOneUser() throws Exception {
        set(worker, ids("USER_VIEW"), ids("TASK_VIEW")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role.name").value("Test Ac Worker"))
                .andExpect(jsonPath("$.data.permissions[?(@.code=='USER_VIEW')].allowed").value(true))
                .andExpect(jsonPath("$.data.permissions[?(@.code=='USER_VIEW')].fromRole").value(false))
                .andExpect(jsonPath("$.data.permissions[?(@.code=='TASK_VIEW')].custom").value(false))
                .andExpect(jsonPath("$.data.permissions[?(@.code=='TASK_VIEW')].allowed").value(false));
        assertThat(Actor.from(worker).permissions()).containsExactlyInAnyOrder("PROJECT_VIEW", "USER_VIEW");
        User colleague = users.saveAndFlush(new User("Zq c", "zq.c", "zq.c@example.com", "x", worker.getRole()));
        assertThat(Actor.from(colleague).permissions()).containsExactlyInAnyOrder("PROJECT_VIEW", "TASK_VIEW");

        set(worker, List.of(), List.of()).andExpect(status().isOk());
        assertThat(Actor.from(worker).permissions()).containsExactlyInAnyOrder("PROJECT_VIEW", "TASK_VIEW");
        mvc.perform(get("/api/v1/users/" + worker.getId() + "/permissions"))
                .andExpect(jsonPath("$.data.permissions.length()").value((int) permissions.count()));
    }

    @Test
    void refusesWrongLists() throws Exception {
        set(worker, ids("USER_VIEW"), ids("USER_VIEW")).andExpect(status().isBadRequest());
        set(worker, List.of(-1L), List.of()).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/users/" + worker.getId() + "/permissions")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.given").exists());
        set(admin, List.of(), ids("USER_VIEW")).andExpect(status().isForbidden());
    }

    @Test
    void nobodyGivesMoreThanTheyHold() throws Exception {
        set(worker, ids("PROJECT_CREATE"), ids("TASK_VIEW")).andExpect(status().isOk());
        actAs(lead);
        set(worker, ids("PROJECT_CREATE", "USER_CREATE"), ids("TASK_VIEW")).andExpect(status().isForbidden());
        set(worker, ids("PROJECT_CREATE"), List.of()).andExpect(status().isForbidden()); // gives TASK_VIEW back
        set(worker, ids("PROJECT_CREATE", "USER_VIEW"), ids("TASK_VIEW")).andExpect(status().isOk());
        set(lead, ids("USER_CREATE"), List.of()).andExpect(status().isForbidden());
        actAs(worker);
        set(worker, List.of(), List.of()).andExpect(status().isForbidden());
    }

    @Test
    void whoIsToldFollowsTheUserAndNotOnlyTheRole() throws Exception {
        assertThat(told()).doesNotContain(lead);
        set(lead, ids("LEAVE_POLICY_MANAGE"), List.of()).andExpect(status().isOk());
        assertThat(told()).contains(lead, admin);
        set(lead, ids("LEAVE_POLICY_MANAGE"), ids("LEAVE_APPROVE")).andExpect(status().isOk());
        assertThat(told()).contains(admin).doesNotContain(lead);
    }

    private List<User> told() {
        return users.findAboveWithPermissions(901, "LEAVE_APPROVE", "LEAVE_POLICY_MANAGE");
    }
}
