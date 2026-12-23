package com.example.project_management_backend.feature.project.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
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
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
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
class ProjectApiTest {

    private static final Set<String> MANAGER = Set.of(
            "PROJECT_VIEW", "PROJECT_CREATE", "PROJECT_UPDATE", "PROJECT_ARCHIVE", "PROJECT_MEMBER_MANAGE");
    private static final String URL = "/api/v1/projects";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;
    @MockitoBean CurrentActorProvider actorProvider;

    User admin;
    User manager;
    User otherManager;
    User member;
    User inactive;
    Project own;
    Project foreign;

    @BeforeEach
    void setUp() {
        Role adminRole = roles.saveAndFlush(new Role("Test Pr Admin", null, 2));
        Role managerRole = roles.saveAndFlush(new Role("Test Pr Manager", null, 3));
        Role memberRole = roles.saveAndFlush(new Role("Test Pr Member", null, 4));
        admin = user("admin", adminRole);
        manager = user("manager", managerRole);
        otherManager = user("other", managerRole);
        member = user("member", memberRole);
        inactive = user("inactive", memberRole);
        inactive.setActive(false);
        users.saveAndFlush(inactive);
        own = project("Zq Own", manager);
        foreign = project("Zq Foreign", otherManager);
        actAs(manager, MANAGER);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private Project project(String name, User owner) {
        return projects.saveAndFlush(new Project(name, "text", owner, null, null, ProjectStatus.PLANNED));
    }

    private void actAs(User user, Set<String> permissions) {
        when(actorProvider.current()).thenReturn(new Actor(user.getId(), user.getRole().getLevel(), permissions));
    }

    private void actAsAdmin() {
        Set<String> all = new HashSet<>(MANAGER);
        all.add("PROJECT_VIEW_ALL");
        actAs(admin, all);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private ResultActions list(String... params) throws Exception {
        MockHttpServletRequestBuilder request = get(URL).param("search", "zq ");
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request).andExpect(status().isOk());
    }

    private static String url(Project project) {
        return URL + "/" + project.getId();
    }

    private static Map<String, Object> addBody(User... added) {
        return Map.of("userIds", java.util.Arrays.stream(added).map(User::getId).toList());
    }

    @Test
    void createsProjectOwnedByCreatorByDefault() throws Exception {
        send(post(URL), Map.of("name", " Zq New ", "startDate", "2027-01-01", "endDate", "2027-01-01"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Zq New"))
                .andExpect(jsonPath("$.data.owner.id").value(manager.getId()))
                .andExpect(jsonPath("$.data.status").value("PLANNED"))
                .andExpect(jsonPath("$.data.startDate").value("2027-01-01"))
                .andExpect(jsonPath("$.data.archived").value(false));
    }

    @Test
    void ownerMustBeActiveAndBelowOwnLevel() throws Exception {
        send(post(URL), Map.of("name", "Zq", "ownerId", member.getId())).andExpect(status().isCreated());
        send(post(URL), Map.of("name", "Zq", "ownerId", otherManager.getId())).andExpect(status().isForbidden());
        send(post(URL), Map.of("name", "Zq", "ownerId", inactive.getId())).andExpect(status().isConflict());
        send(post(URL), Map.of("name", "Zq", "ownerId", -1)).andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidInput() throws Exception {
        send(post(URL), Map.of("name", " ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists());
        send(post(URL), Map.of("name", "Zq", "startDate", "2027-02-01", "endDate", "2027-01-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("End date cannot be before start date"));
        send(post(URL), Map.of("name", "Zq", "status", "UNKNOWN")).andExpect(status().isBadRequest());
        mvc.perform(get(URL).param("status", "UNKNOWN")).andExpect(status().isBadRequest());
        mvc.perform(get(URL).param("page", "2147483647")).andExpect(status().isBadRequest());
        mvc.perform(get(URL).param("page", "1000000").param("size", "100")).andExpect(status().isOk());
    }

    @Test
    void listShowsOnlyOwnAndAssignedProjects() throws Exception {
        list().andExpect(jsonPath("$.data.items[*].name", contains("Zq Own")));

        actAs(member, Set.of("PROJECT_VIEW"));
        list().andExpect(jsonPath("$.data.items", hasSize(0)));
        members.saveAndFlush(new ProjectMember(foreign, member));
        list().andExpect(jsonPath("$.data.items[*].name", contains("Zq Foreign")));

        actAsAdmin();
        list().andExpect(jsonPath("$.data.items[*].name", containsInAnyOrder("Zq Own", "Zq Foreign")));
    }

    @Test
    void listFilters() throws Exception {
        actAsAdmin();
        list("ownerId", manager.getId().toString()).andExpect(jsonPath("$.data.items[*].name", contains("Zq Own")));
        list("status", "ACTIVE").andExpect(jsonPath("$.data.items", hasSize(0)));
        list("archived", "true").andExpect(jsonPath("$.data.items", hasSize(0)));
        list("size", "1").andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.totalItems").value(2));
    }

    @Test
    void outsidersCannotSeeOrChangeAProject() throws Exception {
        mvc.perform(get(url(foreign))).andExpect(status().isForbidden());
        mvc.perform(get(url(foreign) + "/members")).andExpect(status().isForbidden());
        assertCannotManage(foreign);
    }

    @Test
    void teamMembersCanSeeButNotManage() throws Exception {
        members.saveAndFlush(new ProjectMember(foreign, manager));
        mvc.perform(get(url(foreign))).andExpect(status().isOk());
        mvc.perform(get(url(foreign) + "/members")).andExpect(status().isOk());
        assertCannotManage(foreign);
    }

    private void assertCannotManage(Project project) throws Exception {
        send(put(url(project)), Map.of("name", "Zq X")).andExpect(status().isForbidden());
        send(patch(url(project) + "/archive"), Map.of("archived", true)).andExpect(status().isForbidden());
        send(post(url(project) + "/members"), addBody(member)).andExpect(status().isForbidden());
        mvc.perform(delete(url(project) + "/members/" + member.getId())).andExpect(status().isForbidden());
    }

    @Test
    void updateKeepsOwnerAndStatusWhenLeftOut() throws Exception {
        send(put(url(own)), Map.of("name", "Zq A", "status", "ACTIVE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACTIVE"));
        send(put(url(own)), Map.of("name", "Zq B"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Zq B"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.owner.id").value(manager.getId()));
    }

    @Test
    void adminCanHandAProjectToAnotherManager() throws Exception {
        actAsAdmin();
        send(put(url(own)), Map.of("name", "Zq Own", "ownerId", otherManager.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.owner.id").value(otherManager.getId()));
        actAs(manager, MANAGER);
        mvc.perform(get(url(own))).andExpect(status().isForbidden());
    }

    @Test
    void archivedProjectIsReadOnlyUntilRestored() throws Exception {
        send(patch(url(own) + "/archive"), Map.of("archived", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.archived").value(true));
        list().andExpect(jsonPath("$.data.items", hasSize(0)));
        list("archived", "true").andExpect(jsonPath("$.data.items", hasSize(1)));
        mvc.perform(get(url(own))).andExpect(status().isOk());
        send(put(url(own)), Map.of("name", "Zq X")).andExpect(status().isConflict());
        send(post(url(own) + "/members"), addBody(member)).andExpect(status().isConflict());
        mvc.perform(delete(url(own) + "/members/" + member.getId())).andExpect(status().isConflict());

        send(patch(url(own) + "/archive"), Map.of("archived", false)).andExpect(status().isOk());
        send(put(url(own)), Map.of("name", "Zq X")).andExpect(status().isOk());
    }

    @Test
    void addsAndRemovesTeamMembers() throws Exception {
        send(post(url(own) + "/members"), addBody(member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].username", contains("zq.member")))
                .andExpect(jsonPath("$.data[0].role").value("Test Pr Member"));
        // adding again changes nothing
        send(post(url(own) + "/members"), addBody(member)).andExpect(jsonPath("$.data", hasSize(1)));
        mvc.perform(delete(url(own) + "/members/" + member.getId())).andExpect(status().isOk());
        mvc.perform(get(url(own) + "/members")).andExpect(jsonPath("$.data.items", hasSize(0)));
        mvc.perform(delete(url(own) + "/members/" + member.getId())).andExpect(status().isNotFound());
    }

    @Test
    void teamCannotGetPeersInactiveOrUnknownUsers() throws Exception {
        String url = url(own) + "/members";
        send(post(url), addBody(otherManager)).andExpect(status().isForbidden());
        send(post(url), addBody(inactive)).andExpect(status().isConflict());
        send(post(url), Map.of("userIds", List.of(-1))).andExpect(status().isNotFound());
        send(post(url), Map.of("userIds", List.of())).andExpect(status().isBadRequest());
        assertThat(members.findByProjectIdOrderByUserFullNameAscIdAsc(own.getId())).isEmpty();
    }

    @Test
    void deactivatedMemberCanStillBeRemoved() throws Exception {
        members.saveAndFlush(new ProjectMember(own, inactive));
        mvc.perform(delete(url(own) + "/members/" + inactive.getId())).andExpect(status().isOk());
    }

    @Test
    void everyActionNeedsItsPermission() throws Exception {
        actAs(manager, Set.of("PROJECT_VIEW_ALL"));
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        mvc.perform(get(url(own))).andExpect(status().isForbidden());
        mvc.perform(get(url(own) + "/members")).andExpect(status().isForbidden());
        send(post(URL), Map.of("name", "Zq")).andExpect(status().isForbidden());
        assertCannotManage(own);
    }

    @Test
    void unknownProjectIsNotFound() throws Exception {
        mvc.perform(get(URL + "/-1")).andExpect(status().isNotFound());
    }
}
