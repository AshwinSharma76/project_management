package com.example.project_management_backend.feature.comment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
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
class CommentThreadApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @MockitoBean CurrentActorProvider actorProvider;

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private void actAs(User user, String... permissions) {
        when(actorProvider.current())
                .thenReturn(new Actor(user.getId(), user.getRole().getLevel(), Set.of(permissions)));
    }

    /** @param body fields and values, one after the other */
    private ResultActions send(String method, String path, Object... body) throws Exception {
        Map<String, Object> fields = new HashMap<>();
        for (int i = 0; i < body.length; i += 2) {
            fields.put((String) body[i], body[i + 1]);
        }
        return mvc.perform(request(HttpMethod.valueOf(method), "/api/v1" + path)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(fields)));
    }

    private long created(ResultActions result) throws Exception {
        return json.readTree(result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .at("/data/id").asLong();
    }

    private static final String[] ALL = {"PROJECT_VIEW", "PROJECT_CREATE", "PROJECT_MEMBER_MANAGE", "TASK_VIEW",
        "TASK_CREATE", "TASK_COMMENT"};

    User owner;
    User ravi;
    User sam;
    User stranger;
    String url;

    @BeforeEach
    void setUp() throws Exception {
        Role low = roles.saveAndFlush(new Role("Test Co Low", null, 40));
        owner = user("owner", roles.saveAndFlush(new Role("Test Co High", null, 30)));
        ravi = user("ravi", low);
        sam = user("sam", low);
        stranger = user("stranger", low);
        actAs(owner, ALL);
        long project = created(send("POST", "/projects", "name", "Zq"));
        send("POST", "/projects/" + project + "/members", "userIds", List.of(ravi.getId(), sam.getId()))
                .andExpect(status().isOk());
        url = "/tasks/" + created(send("POST", "/projects/" + project + "/tasks", "title", "T")) + "/comments";
    }

    private ResultActions bell(User user) throws Exception {
        actAs(user, ALL);
        return send("GET", "/notifications").andExpect(status().isOk());
    }

    @Test
    void answersStayInTheirThread() throws Exception {
        long first = created(send("POST", url, "text", "First"));
        long second = created(send("POST", url, "text", "Second"));
        actAs(ravi, ALL);
        long answer = created(send("POST", url, "text", "Answer", "parentId", first));
        actAs(sam, ALL);
        send("POST", url, "text", "Answer to the answer", "parentId", answer).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.parentId").value(first));
        send("GET", url).andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.items[*].text", contains("First", "Second")))
                .andExpect(jsonPath("$.data.items[0].replies[*].text", contains("Answer", "Answer to the answer")))
                .andExpect(jsonPath("$.data.items[1].replies", hasSize(0)));
        send("GET", url + "?search=to the ans").andExpect(jsonPath("$.data.items[*].text", contains("First")));
        send("POST", url, "text", "x", "parentId", 0).andExpect(status().isNotFound());
        // Ravi answered the owner, Sam answered Ravi
        bell(owner).andExpect(jsonPath("$.data.items[1].type").value("COMMENT_REPLY"))
                .andExpect(jsonPath("$.data.items[1].commentId").value(answer))
                .andExpect(jsonPath("$.data.items[0].type").value("COMMENT_ADDED"));
        bell(ravi).andExpect(jsonPath("$.data.items[*].type", contains("COMMENT_REPLY")));
        assertThat(second).isGreaterThan(first);
    }

    @Test
    void mentionsReachOnlyPeopleOfTheProjectAndOnlyOnce() throws Exception {
        send("POST", url, "text", "@stranger", "mentionedUserIds", List.of(stranger.getId()))
                .andExpect(status().isConflict());
        actAs(ravi, ALL);
        long comment = created(send("POST", url, "text", "@owner @sam @me",
                "mentionedUserIds", List.of(owner.getId(), sam.getId(), ravi.getId()))
                .andExpect(jsonPath("$.data.mentions", hasSize(3))));
        bell(owner).andExpect(jsonPath("$.data.items[*].type", contains("COMMENT_MENTION")));
        bell(sam).andExpect(jsonPath("$.data.items[*].type", contains("COMMENT_MENTION")));
        bell(ravi).andExpect(jsonPath("$.data.totalItems").value(0));
        // Editing tells nobody twice
        send("PUT", "/comments/" + comment, "text", "Changed", "mentionedUserIds", List.of(sam.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.editedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.mentions[*].id", contains(sam.getId().intValue())));
        bell(sam).andExpect(jsonPath("$.data.totalItems").value(1));
        actAs(ravi, ALL);
        send("PUT", "/comments/" + comment, "text", "Nobody").andExpect(status().isOk());
        send("PUT", "/comments/" + comment, "text", "Again", "mentionedUserIds", List.of(sam.getId()))
                .andExpect(status().isOk());
        bell(sam).andExpect(jsonPath("$.data.totalItems").value(1));
    }

    @Test
    void onlyTheAuthorChangesAComment() throws Exception {
        long first = created(send("POST", url, "text", "Secret"));
        actAs(ravi, ALL);
        long answer = created(send("POST", url, "text", "Answer", "parentId", first));
        send("PUT", "/comments/" + first, "text", "x").andExpect(status().isForbidden());
        send("DELETE", "/comments/" + first).andExpect(status().isForbidden());

        actAs(owner, ALL);
        send("DELETE", "/comments/" + first).andExpect(status().isOk());
        send("GET", url).andExpect(jsonPath("$.data.items[0].deleted").value(true))
                .andExpect(jsonPath("$.data.items[0].text").isEmpty())
                .andExpect(jsonPath("$.data.items[0].replies", hasSize(1)));
        send("GET", url + "?search=secret").andExpect(jsonPath("$.data.totalItems").value(0));
        send("PUT", "/comments/" + first, "text", "x").andExpect(status().isNotFound());
        send("POST", url, "text", "x", "parentId", first).andExpect(status().isNotFound());

        actAs(ravi, ALL);
        send("DELETE", "/comments/" + answer).andExpect(status().isOk());
        send("GET", url).andExpect(jsonPath("$.data.totalItems").value(0));
    }
}
