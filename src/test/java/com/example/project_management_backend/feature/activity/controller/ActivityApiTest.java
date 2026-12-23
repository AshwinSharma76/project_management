package com.example.project_management_backend.feature.activity.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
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
class ActivityApiTest {

    private static final Set<String> ALL = Set.of("PROJECT_VIEW", "PROJECT_CREATE", "PROJECT_UPDATE",
            "PROJECT_ARCHIVE", "PROJECT_MEMBER_MANAGE", "TASK_VIEW", "TASK_CREATE", "TASK_UPDATE", "TASK_STATUS",
            "TASK_COMMENT");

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
        manager = user("manager", roles.saveAndFlush(new Role("Test Ac Manager", null, 3)));
        Role memberRole = roles.saveAndFlush(new Role("Test Ac Member", null, 4));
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

    private ResultActions history(String of) throws Exception {
        return mvc.perform(get(of + "/activity")).andExpect(status().isOk());
    }

    @Test
    void projectHistoryCoversProjectTeamTasksAndComments() throws Exception {
        send(post(task + "/comments"), Map.of("text", "hi")).andExpect(status().isCreated());
        send(patch(project + "/archive"), Map.of("archived", true)).andExpect(status().isOk());
        send(patch(project + "/archive"), Map.of("archived", false)).andExpect(status().isOk());
        history(project)
                .andExpect(jsonPath("$.data.items[*].type", contains("PROJECT_RESTORED", "PROJECT_ARCHIVED",
                        "COMMENT_ADDED", "TASK_CREATED", "MEMBER_ADDED", "PROJECT_CREATED")))
                .andExpect(jsonPath("$.data.items[0].actor.id").value(manager.getId()))
                .andExpect(jsonPath("$.data.items[0].task").isEmpty())
                .andExpect(jsonPath("$.data.items[3].task.title").value("Zq Task"))
                .andExpect(jsonPath("$.data.items[3].changes[0].to").value("Zq member"))
                .andExpect(jsonPath("$.data.items[4].changes[0].field").value("member"));
        mvc.perform(get(project + "/activity").param("size", "2").param("page", "2"))
                .andExpect(jsonPath("$.data.items[*].type", contains("MEMBER_ADDED", "PROJECT_CREATED")));
    }

    @Test
    void taskHistoryShowsOldAndNewValues() throws Exception {
        actAs(member, ALL);
        send(patch(task + "/status"), Map.of("status", "DONE")).andExpect(status().isOk());
        actAs(manager, ALL);
        send(put(task), Map.of("title", "Zq New", "description", "long", "priority", "HIGH",
                "dueDate", "2027-01-01")).andExpect(status().isOk());
        history(task)
                .andExpect(jsonPath("$.data.items[*].type",
                        contains("TASK_UPDATED", "TASK_STATUS_CHANGED", "TASK_CREATED")))
                .andExpect(jsonPath("$.data.items[0].changes[*].field",
                        contains("title", "description", "priority", "assignee", "dueDate")))
                .andExpect(jsonPath("$.data.items[0].changes[*].from",
                        contains("Zq Task", null, "MEDIUM", "Zq member", null)))
                .andExpect(jsonPath("$.data.items[0].changes[*].to",
                        contains("Zq New", null, "HIGH", null, "2027-01-01")))
                .andExpect(jsonPath("$.data.items[1].actor.id").value(member.getId()))
                .andExpect(jsonPath("$.data.items[1].changes[0].from").value("TODO"))
                .andExpect(jsonPath("$.data.items[1].changes[0].to").value("DONE"));
    }

    @Test
    void savingWithoutAChangeLeavesNoTrace() throws Exception {
        send(put(task), Map.of("title", "Zq Task", "assigneeId", member.getId())).andExpect(status().isOk());
        send(patch(task + "/status"), Map.of("status", "TODO")).andExpect(status().isOk());
        send(put(project), Map.of("name", "Zq")).andExpect(status().isOk());
        send(patch(project + "/archive"), Map.of("archived", false)).andExpect(status().isOk());
        send(post(project + "/members"), Map.of("userIds", List.of(member.getId()))).andExpect(status().isOk());
        history(project).andExpect(jsonPath("$.data.items", hasSize(3)));
    }

    @Test
    void refusedActionsLeaveNoTrace() throws Exception {
        send(put(task), Map.of("title", "Zq", "assigneeId", outsider.getId())).andExpect(status().isConflict());
        actAs(outsider, ALL);
        send(patch(task + "/status"), Map.of("status", "DONE")).andExpect(status().isForbidden());
        actAs(manager, ALL);
        history(task).andExpect(jsonPath("$.data.items", hasSize(1)));
    }

    @Test
    void leavingTheTeamShowsInTheHistoryOfTheTask() throws Exception {
        mvc.perform(delete(project + "/members/" + member.getId())).andExpect(status().isOk());
        history(task)
                .andExpect(jsonPath("$.data.items[0].changes[0].field").value("assignee"))
                .andExpect(jsonPath("$.data.items[0].changes[0].from").value("Zq member"))
                .andExpect(jsonPath("$.data.items[0].changes[0].to", nullValue()));
        history(project).andExpect(jsonPath("$.data.items[1].type").value("MEMBER_REMOVED"));
    }

    @Test
    void projectEditsAndOwnerChange() throws Exception {
        send(put(project), Map.of("name", "Zq 2", "status", "ACTIVE", "ownerId", member.getId()))
                .andExpect(status().isOk());
        actAs(member, ALL);
        history(project)
                .andExpect(jsonPath("$.data.items[0].type").value("PROJECT_UPDATED"))
                .andExpect(jsonPath("$.data.items[0].changes[*].field", contains("name", "owner", "status")))
                .andExpect(jsonPath("$.data.items[0].changes[1].to").value("Zq member"));
    }

    @Test
    void historyFollowsProjectAccess() throws Exception {
        actAs(member, Set.of("PROJECT_VIEW", "TASK_VIEW"));
        history(project);
        history(task);
        actAs(outsider, ALL);
        mvc.perform(get(project + "/activity")).andExpect(status().isForbidden());
        mvc.perform(get(task + "/activity")).andExpect(status().isForbidden());
        actAs(manager, Set.of("PROJECT_VIEW"));
        mvc.perform(get(project + "/activity")).andExpect(status().isForbidden());
        mvc.perform(get(task + "/activity")).andExpect(status().isForbidden());
        actAs(manager, ALL);
        mvc.perform(get("/api/v1/projects/-1/activity")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tasks/-1/activity")).andExpect(status().isNotFound());
        mvc.perform(get(project + "/activity").param("size", "0")).andExpect(status().isBadRequest());
    }
}
