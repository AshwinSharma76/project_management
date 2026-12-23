package com.example.project_management_backend.feature.notification.controller;

import static org.hamcrest.Matchers.contains;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class NotificationApiTest {

    private static final Set<String> ALL = Set.of("PROJECT_VIEW", "PROJECT_CREATE", "PROJECT_UPDATE",
            "PROJECT_ARCHIVE", "PROJECT_MEMBER_MANAGE", "TASK_VIEW", "TASK_CREATE", "TASK_UPDATE", "TASK_STATUS",
            "TASK_COMMENT");

    private static final String URL = "/api/v1/notifications";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @MockitoBean CurrentActorProvider actorProvider;

    User manager;
    User member;
    User outsider;
    String project;
    String task;

    @BeforeEach
    void setUp() throws Exception {
        manager = user("manager", roles.saveAndFlush(new Role("Test No Manager", null, 3)));
        Role memberRole = roles.saveAndFlush(new Role("Test No Member", null, 4));
        member = user("member", memberRole);
        outsider = user("outsider", memberRole);
        actAs(manager, ALL);
        project = "/api/v1/projects/" + created(send(post("/api/v1/projects"), Map.of("name", "Zq")));
        send(post(project + "/members"), Map.of("userIds", List.of(member.getId()))).andExpect(status().isOk());
        task = "/api/v1/tasks/" + created(send(post(project + "/tasks"),
                Map.of("title", "Zq Task", "assigneeId", member.getId())));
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

    private long created(ResultActions result) throws Exception {
        String body = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/data/id").asLong();
    }

    private ResultActions inbox(User user, String... params) throws Exception {
        actAs(user, ALL);
        MockHttpServletRequestBuilder request = get(URL);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request).andExpect(status().isOk());
    }

    private void expectUnread(User user, int count) throws Exception {
        actAs(user, ALL);
        mvc.perform(get(URL + "/unread-count")).andExpect(jsonPath("$.data.count").value(count));
    }

    private void comment(User user) throws Exception {
        actAs(user, ALL);
        send(post(task + "/comments"), Map.of("text", "hi")).andExpect(status().isCreated());
    }

    private void edit(Map<String, Object> body) throws Exception {
        actAs(manager, ALL);
        send(put(task), body).andExpect(status().isOk());
    }

    @Test
    void assigneeIsToldAboutANewTask() throws Exception {
        inbox(member)
                .andExpect(jsonPath("$.data.items[*].type", contains("TASK_ASSIGNED")))
                .andExpect(jsonPath("$.data.items[0].actor.id").value(manager.getId()))
                .andExpect(jsonPath("$.data.items[0].task.title").value("Zq Task"))
                .andExpect(jsonPath("$.data.items[0].project.name").value("Zq"))
                .andExpect(jsonPath("$.data.items[0].read").value(false));
        expectUnread(member, 1);
        expectUnread(manager, 0);
    }

    @Test
    void editsTellOnlyANewAssignee() throws Exception {
        edit(Map.of("title", "Changed", "assigneeId", member.getId()));
        expectUnread(member, 1);
        edit(Map.of("title", "Changed", "assigneeId", manager.getId()));
        expectUnread(manager, 0);
        edit(Map.of("title", "Changed"));
        edit(Map.of("title", "Changed", "assigneeId", member.getId()));
        expectUnread(member, 2);
    }

    @Test
    void commentTellsOwnerAssigneeAndEarlierCommentersButNotTheAuthor() throws Exception {
        actAs(manager, ALL);
        send(post(project + "/members"), Map.of("userIds", List.of(outsider.getId()))).andExpect(status().isOk());
        comment(outsider);
        expectUnread(manager, 1);
        expectUnread(member, 2);
        expectUnread(outsider, 0);
        comment(manager);
        expectUnread(manager, 1);
        expectUnread(member, 3);
        inbox(outsider).andExpect(jsonPath("$.data.items[*].type", contains("COMMENT_ADDED")));
    }

    @Test
    void readOneAndReadAll() throws Exception {
        comment(manager);
        String body = inbox(member).andReturn().getResponse().getContentAsString();
        long newest = json.readTree(body).at("/data/items/0/id").asLong();
        mvc.perform(patch(URL + "/" + newest + "/read")).andExpect(status().isOk());
        mvc.perform(patch(URL + "/" + newest + "/read")).andExpect(status().isOk());
        expectUnread(member, 1);
        inbox(member, "unreadOnly", "true").andExpect(jsonPath("$.data.items[*].type", contains("TASK_ASSIGNED")));
        inbox(member).andExpect(jsonPath("$.data.items", hasSize(2)));

        // Somebody else can neither read nor clear them
        actAs(outsider, ALL);
        mvc.perform(patch(URL + "/" + newest + "/read")).andExpect(status().isNotFound());
        mvc.perform(patch(URL + "/read-all")).andExpect(status().isOk());
        expectUnread(member, 1);
        mvc.perform(patch(URL + "/read-all")).andExpect(status().isOk());
        expectUnread(member, 0);
    }

    @Test
    void leavingTheProjectHidesItsNotifications() throws Exception {
        actAs(manager, ALL);
        mvc.perform(delete(project + "/members/" + member.getId())).andExpect(status().isOk());
        inbox(member).andExpect(jsonPath("$.data.items", hasSize(0)));
        expectUnread(member, 0);
    }
}
