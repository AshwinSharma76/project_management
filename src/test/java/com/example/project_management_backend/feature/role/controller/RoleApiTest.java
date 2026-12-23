package com.example.project_management_backend.feature.role.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.permission.entity.Permission;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class RoleApiTest {

    @Autowired MockMvc mvc;
    @Autowired RoleRepository roles;
    @Autowired PermissionRepository permissions;
    @Autowired UserRepository users;
    @MockitoBean CurrentActorProvider actorProvider;

    Role peer;
    Role lower;

    @BeforeEach
    void setUp() {
        peer = roles.saveAndFlush(new Role("Test Peer", null, 2));
        lower = roles.saveAndFlush(new Role("Test Lower", null, 3));
        actAsAdminWith(permissions.findAll().stream().map(Permission::getCode).collect(Collectors.toSet()));
    }

    void actAsAdminWith(Set<String> codes) {
        when(actorProvider.current()).thenReturn(new Actor(1L, 2, codes));
    }

    long permissionId(String code) {
        return permissions.findAll().stream().filter(p -> p.getCode().equals(code)).findFirst().orElseThrow().getId();
    }

    static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static String role(String name, int level) {
        return "{\"name\":\"%s\",\"description\":\"d\",\"level\":%d}".formatted(name, level);
    }

    @Test
    void createsRoleBelowOwnLevel() throws Exception {
        mvc.perform(json(post("/api/v1/roles"), role("  Test New ", 3)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Test New"))
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.createdAt").isNotEmpty());
    }

    @Test
    void cannotCreateRoleAtOrAboveOwnLevel() throws Exception {
        mvc.perform(json(post("/api/v1/roles"), role("Test New", 2))).andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/roles"), role("Test New", 1))).andExpect(status().isForbidden());
    }

    @Test
    void rejectsDuplicateNameIgnoringCase() throws Exception {
        mvc.perform(json(post("/api/v1/roles"), role("test LOWER", 3))).andExpect(status().isConflict());
        Role other = roles.saveAndFlush(new Role("Test Other", null, 3));
        mvc.perform(json(put("/api/v1/roles/" + other.getId()), role("Test Lower", 3)))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidInput() throws Exception {
        mvc.perform(json(post("/api/v1/roles"), "{\"name\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.level").exists());
    }

    @Test
    void listsOnlyRolesBelowOwnLevel() throws Exception {
        mvc.perform(get("/api/v1/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].level", everyItem(greaterThan(2))))
                .andExpect(jsonPath("$.data.items[*].name", hasItem("Test Lower")))
                .andExpect(jsonPath("$.data.items[*].name", not(hasItem("Test Peer"))));
    }

    @Test
    void peerRoleIsOffLimitsForEveryAction() throws Exception {
        String url = "/api/v1/roles/" + peer.getId();
        mvc.perform(get(url)).andExpect(status().isForbidden());
        mvc.perform(json(put(url), role("Test Peer", 3))).andExpect(status().isForbidden());
        mvc.perform(json(patch(url + "/status"), "{\"active\":false}")).andExpect(status().isForbidden());
        mvc.perform(get(url + "/permissions")).andExpect(status().isForbidden());
        mvc.perform(json(post(url + "/permissions"), "{\"permissionIds\":[" + permissionId("TASK_VIEW") + "]}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(url + "/permissions/" + permissionId("TASK_VIEW"))).andExpect(status().isForbidden());
    }

    @Test
    void updatesRoleButCannotRaiseItToOwnLevel() throws Exception {
        String url = "/api/v1/roles/" + lower.getId();
        mvc.perform(json(put(url), role("Test Renamed", 5)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Test Renamed"))
                .andExpect(jsonPath("$.data.level").value(5));
        mvc.perform(json(put(url), role("Test Renamed", 2))).andExpect(status().isForbidden());
    }

    @Test
    void deactivatesAndReactivates() throws Exception {
        String url = "/api/v1/roles/" + lower.getId() + "/status";
        mvc.perform(json(patch(url), "{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(false));
        mvc.perform(json(patch(url), "{\"active\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(true));
        mvc.perform(json(patch(url), "{}")).andExpect(status().isBadRequest());
    }

    @Test
    void assignsAndRevokesPermission() throws Exception {
        String url = "/api/v1/roles/" + lower.getId() + "/permissions";
        long id = permissionId("TASK_VIEW");
        mvc.perform(json(post(url), "{\"permissionIds\":[" + id + "]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[*].code", contains("TASK_VIEW")));
        mvc.perform(delete(url + "/" + id)).andExpect(status().isOk());
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)));
        mvc.perform(delete(url + "/" + id)).andExpect(status().isNotFound());
        mvc.perform(json(post(url), "{\"permissionIds\":[-1]}")).andExpect(status().isNotFound());
    }

    @Test
    void replacesAllPermissions() throws Exception {
        String url = "/api/v1/roles/" + lower.getId() + "/permissions";
        long view = permissionId("USER_VIEW");
        long create = permissionId("USER_CREATE");
        long update = permissionId("USER_UPDATE");
        mvc.perform(json(put(url), "{\"permissionIds\":[" + view + "," + create + "]}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(json(put(url), "{\"permissionIds\":[-1]}")).andExpect(status().isNotFound());
        actAsAdminWith(Set.of("ROLE_PERMISSION_MANAGE", "USER_UPDATE"));
        mvc.perform(json(put(url), "{\"permissionIds\":[" + view + "," + update + "]}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].code", containsInAnyOrder("USER_VIEW", "USER_UPDATE")));
        mvc.perform(json(put(url), "{\"permissionIds\":[" + create + "]}")).andExpect(status().isForbidden());
        mvc.perform(json(put(url), "{\"permissionIds\":[]}")).andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void deletesARoleWithoutUsers() throws Exception {
        String url = "/api/v1/roles/" + lower.getId();
        mvc.perform(json(post(url + "/permissions"), "{\"permissionIds\":[" + permissionId("USER_VIEW") + "]}"))
                .andExpect(status().isOk());
        User user = users.saveAndFlush(new User("Zq Role", "zq.role", "zq.role@example.com", "x", lower));
        mvc.perform(delete(url)).andExpect(status().isConflict());
        users.delete(user);
        mvc.perform(delete("/api/v1/roles/" + peer.getId())).andExpect(status().isForbidden());
        mvc.perform(delete(url)).andExpect(status().isOk());
        mvc.perform(get(url)).andExpect(status().isNotFound());
        actAsAdminWith(Set.of("ROLE_STATUS"));
        mvc.perform(delete(url)).andExpect(status().isForbidden());
    }

    @Test
    void cannotGrantPermissionActorDoesNotHold() throws Exception {
        actAsAdminWith(Set.of("ROLE_VIEW", "ROLE_PERMISSION_MANAGE"));
        String url = "/api/v1/roles/" + lower.getId() + "/permissions";
        mvc.perform(json(post(url), "{\"permissionIds\":[" + permissionId("USER_CREATE") + "]}"))
                .andExpect(status().isForbidden());
        mvc.perform(get(url)).andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void everyActionNeedsItsPermission() throws Exception {
        actAsAdminWith(Set.of());
        String url = "/api/v1/roles/" + lower.getId();
        mvc.perform(json(post("/api/v1/roles"), role("Test New", 3))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/roles")).andExpect(status().isForbidden());
        mvc.perform(get(url)).andExpect(status().isForbidden());
        mvc.perform(json(put(url), role("Test Lower", 3))).andExpect(status().isForbidden());
        mvc.perform(json(patch(url + "/status"), "{\"active\":false}")).andExpect(status().isForbidden());
        mvc.perform(get(url + "/permissions")).andExpect(status().isForbidden());
        mvc.perform(json(post(url + "/permissions"), "{\"permissionIds\":[1]}")).andExpect(status().isForbidden());
        mvc.perform(delete(url + "/permissions/1")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/permissions")).andExpect(status().isForbidden());
    }

    @Test
    void listsPermissionsByModule() throws Exception {
        mvc.perform(get("/api/v1/permissions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ROLES[*].code", hasItem("ROLE_CREATE")))
                .andExpect(jsonPath("$.data.TASKS[*].code", hasItem("TASK_VIEW")));
    }

    @Test
    void unknownRoleIsNotFound() throws Exception {
        mvc.perform(get("/api/v1/roles/-1")).andExpect(status().isNotFound());
    }

    @Test
    void everyPermissionIsExplainedInASentence() {
        List<Permission> all = permissions.findAll();
        assertThat(all).extracting(Permission::getCode).containsExactlyInAnyOrderElementsOf(PermissionCode.ALL);
        assertThat(all).extracting(Permission::getDescription).doesNotHaveDuplicates()
                .allMatch(d -> d.matches("[A-Z].{35,}\\."), "a sentence that says what the user may do");
    }
}
