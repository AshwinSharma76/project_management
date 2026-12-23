package com.example.project_management_backend.common.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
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

/** Paging, sorting and searching of every list. Runs against the local database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class ListApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @MockitoBean CurrentActorProvider actorProvider;

    User member;
    long project;
    long task;

    @BeforeEach
    void setUp() throws Exception {
        Role top = roles.saveAndFlush(new Role("Test Li Top", null, 1));
        Role low = roles.saveAndFlush(new Role("Test Li Low", null, 40));
        User owner = users.saveAndFlush(new User("Zq Owner", "zq.owner", "zq.owner@example.com", "x", top));
        member = users.saveAndFlush(new User("Zq Member", "zq.member", "zq.member@example.com", "x", low));
        when(actorProvider.current()).thenReturn(new Actor(owner.getId(), 1, Set.of("USER_VIEW", "ROLE_VIEW",
                "PROJECT_VIEW", "PROJECT_CREATE", "PROJECT_MEMBER_MANAGE", "TASK_VIEW", "TASK_CREATE", "TASK_COMMENT",
                "ATTENDANCE_VIEW", "LEAVE_APPROVE", "LEAVE_POLICY_MANAGE", "DEPARTMENT_MANAGE", "ATTENDANCE_APPROVE")));
        project = create("/projects", Map.of("name", "Zq Project"));
        send("/projects/" + project + "/members", Map.of("userIds", List.of(member.getId())))
                .andExpect(status().isOk());
        task = create("/projects/" + project + "/tasks", Map.of("title", "Zq beta", "priority", "LOW",
                "dueDate", "2027-02-01", "assigneeId", owner.getId()));
        create("/projects/" + project + "/tasks", Map.of("title", "zq Alpha", "priority", "HIGH"));
        create("/projects/" + project + "/tasks", Map.of("title", "Zq gamma", "priority", "MEDIUM",
                "dueDate", "2027-01-01", "assigneeId", member.getId()));
        create("/tasks/" + task + "/comments", Map.of("text", "Zq first 100%"));
        create("/tasks/" + task + "/comments", Map.of("text", "Zq second"));
    }

    private ResultActions send(String path, Object body) throws Exception {
        return mvc.perform(post("/api/v1" + path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private long create(String path, Object body) throws Exception {
        return json.readTree(send(path, body).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).at("/data/id").asLong();
    }

    private ResultActions list(String path, String... params) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1" + path);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request);
    }

    @Test
    void everyListAcceptsItsSortFieldsSearchAndPaging() throws Exception {
        String tasks = "title status priority dueDate createdAt updatedAt ";
        Map<String, String> lists = new LinkedHashMap<>();
        lists.put("/users", "fullName username email role department manager joiningDate createdAt");
        lists.put("/roles", "level name createdAt");
        lists.put("/projects", "name status owner startDate endDate createdAt updatedAt");
        lists.put("/projects/" + project + "/members", "fullName username role projectRole addedAt");
        lists.put("/projects/" + project + "/milestones", "dueDate name createdAt");
        lists.put("/shifts", "name startTime createdAt");
        lists.put("/attendance/corrections/my", "createdAt date status");
        lists.put("/attendance/corrections", "createdAt date status user");
        lists.put("/projects/" + project + "/tasks", tasks + "assignee");
        lists.put("/tasks/my", tasks + "project");
        lists.put("/tasks/" + task + "/comments", "createdAt author");
        lists.put("/projects/" + project + "/activity", "createdAt actor");
        lists.put("/tasks/" + task + "/activity", "createdAt actor");
        lists.put("/notifications", "createdAt actor");
        lists.put("/attendance", "date user checkInAt checkOutAt lateMinutes overtimeMinutes");
        lists.put("/leaves/my", "createdAt startDate endDate days status leaveType");
        lists.put("/leaves", "createdAt startDate endDate days status leaveType user");
        lists.put("/departments", "name createdAt");
        lists.put("/leave-types", "createdAt name daysPerYear");
        lists.put("/holidays", "date name");
        for (Map.Entry<String, String> entry : lists.entrySet()) {
            String path = entry.getKey();
            String all = null;
            for (String field : entry.getValue().split(" ")) {
                for (String direction : List.of("", ",asc", ",desc")) {
                    String body = list(path, "sort", field + direction, "search", "", "size", "100")
                            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                    // Sorting never adds or removes rows
                    String total = json.readTree(body).at("/data/totalItems").asText();
                    assertThat(total).as(path + " " + field).isNotEmpty().isEqualTo(all == null ? total : all);
                    all = total;
                }
            }
            list(path, "sort", "passwordHash").andExpect(status().isBadRequest()).andExpect(jsonPath("$.message")
                    .value(startsWith("sort must be one of " + entry.getValue().split(" ")[0])));
            list(path, "search", "no such thing %").andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalItems").value(0));
            list(path, "size", "101").andExpect(status().isBadRequest());
            list(path, "page", "-1").andExpect(status().isBadRequest());
            list(path, "page", "50").andExpect(status().isOk()).andExpect(jsonPath("$.data.items", hasSize(0)));
        }
    }

    @Test
    void sortsAsPeopleExpect() throws Exception {
        String url = "/projects/" + project + "/tasks";
        String titles = "$.data.items[*].title";
        list(url).andExpect(jsonPath(titles, contains("Zq gamma", "zq Alpha", "Zq beta")));
        list(url, "sort", "title").andExpect(jsonPath(titles, contains("zq Alpha", "Zq beta", "Zq gamma")));
        list(url, "sort", "priority,desc").andExpect(jsonPath(titles, contains("zq Alpha", "Zq gamma", "Zq beta")));
        // Without a due date or assignee: last in both directions, but never missing
        list(url, "sort", "dueDate").andExpect(jsonPath(titles, contains("Zq gamma", "Zq beta", "zq Alpha")));
        list(url, "sort", "dueDate,desc").andExpect(jsonPath(titles, contains("Zq beta", "Zq gamma", "zq Alpha")));
        list(url, "sort", "assignee").andExpect(jsonPath(titles, contains("Zq gamma", "Zq beta", "zq Alpha")));
        list(url, "sort", "title", "size", "2", "page", "1").andExpect(jsonPath(titles, contains("Zq gamma")))
                .andExpect(jsonPath("$.data.totalPages").value(2));
    }

    @Test
    void searchesAndFilters() throws Exception {
        list("/tasks/my", "search", "zq proj").andExpect(jsonPath("$.data.totalItems").value(1));
        list("/tasks/my", "priority", "HIGH").andExpect(jsonPath("$.data.totalItems").value(0));
        list("/tasks/" + task + "/comments", "search", "100%")
                .andExpect(jsonPath("$.data.items[*].text", contains("Zq first 100%")));
        list("/projects/" + project + "/members", "search", "ZQ.MEM")
                .andExpect(jsonPath("$.data.items[*].username", contains("zq.member")));
        // Emails are not part of the answer, so they cannot be guessed by searching either
        list("/projects/" + project + "/members", "search", "example.com")
                .andExpect(jsonPath("$.data.totalItems").value(0));
        list("/projects/" + project + "/activity", "type", "COMMENT_ADDED", "search", "beta")
                .andExpect(jsonPath("$.data.totalItems").value(2));
        long department = create("/departments", Map.of("name", "Zq IT"));
        list("/departments", "search", "zq i", "active", "true").andExpect(jsonPath("$.data.totalItems").value(1));
        list("/departments", "search", "zq i", "active", "false").andExpect(jsonPath("$.data.totalItems").value(0));
        list("/users", "departmentId", "" + department).andExpect(jsonPath("$.data.totalItems").value(0));
        list("/roles", "search", "test li").andExpect(jsonPath("$.data.items[*].name", contains("Test Li Low")));
        list("/leave-types", "search", "sick").andExpect(jsonPath("$.data.totalItems").value(1));
    }
}
