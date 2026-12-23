package com.example.project_management_backend.feature.project.controller;

import static org.hamcrest.Matchers.contains;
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
class ProjectPlanningApiTest {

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

    private static final String[] MANAGE = {"PROJECT_VIEW", "PROJECT_CREATE", "PROJECT_UPDATE",
        "PROJECT_MEMBER_MANAGE", "TASK_VIEW", "TASK_CREATE", "TASK_UPDATE", "TASK_STATUS", "TASK_COMMENT"};
    private static final String[] WORK = {"PROJECT_VIEW", "TASK_VIEW", "TASK_STATUS", "TASK_COMMENT"};

    User owner;
    User lead;
    User viewer;
    long project;

    @BeforeEach
    void setUp() throws Exception {
        Role low = roles.saveAndFlush(new Role("Test Pl Low", null, 40));
        owner = user("owner", roles.saveAndFlush(new Role("Test Pl High", null, 30)));
        lead = user("lead", low);
        viewer = user("viewer", low);
        actAs(owner, MANAGE);
        project = created(send("POST", "/projects", "name", "Zq Old", "description", "Text",
                "startDate", "2026-01-01", "endDate", "2026-01-31"));
        send("POST", "/projects/" + project + "/members", "userIds", List.of(lead.getId()), "role", "LEAD")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].projectRole").value("LEAD"));
        send("POST", "/projects/" + project + "/members", "userIds", List.of(viewer.getId()), "role", "VIEWER")
                .andExpect(status().isOk());
    }

    private String tasks() {
        return "/projects/" + project + "/tasks";
    }

    @Test
    void aLeadPlansTheWorkWithoutTheSystemPermissions() throws Exception {
        actAs(lead, WORK);
        send("GET", "/projects/" + project).andExpect(jsonPath("$.data.myRole").value("LEAD"));
        send("GET", "/projects").andExpect(jsonPath("$.data.items[0].myRole").value("LEAD"));
        long task = created(send("POST", tasks(), "title", "By lead", "assigneeId", owner.getId()));
        send("PUT", "/tasks/" + task, "title", "Changed").andExpect(status().isOk());
        send("PATCH", "/tasks/" + task + "/status", "status", "DONE").andExpect(status().isOk());
        created(send("POST", "/projects/" + project + "/milestones", "name", "M"));
        // The project itself and its team stay with the owner
        send("PUT", "/projects/" + project, "name", "x").andExpect(status().isForbidden());
        send("POST", "/projects/" + project + "/members", "userIds", List.of(viewer.getId()))
                .andExpect(status().isForbidden());
        actAs(lead, MANAGE);
        send("PATCH", "/projects/" + project + "/members/" + viewer.getId(), "role", "LEAD")
                .andExpect(status().isForbidden());
    }

    @Test
    void aViewerOnlyReads() throws Exception {
        long task = created(send("POST", tasks(), "title", "T"));
        send("POST", tasks(), "title", "T", "assigneeId", viewer.getId()).andExpect(status().isConflict());
        actAs(viewer, MANAGE);
        send("GET", tasks()).andExpect(status().isOk());
        send("GET", "/projects/" + project + "/milestones").andExpect(status().isOk());
        send("POST", tasks(), "title", "T").andExpect(status().isForbidden());
        send("PATCH", "/tasks/" + task + "/status", "status", "DONE").andExpect(status().isForbidden());
        send("POST", "/tasks/" + task + "/comments", "text", "x").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Viewers of a project can only read"));
        send("POST", "/projects/" + project + "/milestones", "name", "M").andExpect(status().isForbidden());
    }

    @Test
    void becomingAViewerTakesTheOpenTasksAway() throws Exception {
        long open = created(send("POST", tasks(), "title", "Open", "assigneeId", lead.getId()));
        String member = "/projects/" + project + "/members/" + lead.getId();
        send("PATCH", member, "role", "OWNER").andExpect(status().isBadRequest());
        send("PATCH", member, "role", "VIEWER").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projectRole").value("VIEWER"));
        send("GET", "/tasks/" + open).andExpect(jsonPath("$.data.assignee").isEmpty());
        send("GET", "/projects/" + project + "/members?sort=projectRole,desc")
                .andExpect(jsonPath("$.data.items[*].projectRole", contains("VIEWER", "VIEWER")));
    }

    @Test
    void aViewerCannotReopenAFinishedTask() throws Exception {
        long task = created(send("POST", tasks(), "title", "T", "assigneeId", lead.getId()));
        send("PATCH", "/tasks/" + task + "/status", "status", "DONE").andExpect(status().isOk());
        send("PATCH", "/projects/" + project + "/members/" + lead.getId(), "role", "VIEWER")
                .andExpect(status().isOk());
        actAs(lead, WORK);
        send("PATCH", "/tasks/" + task + "/status", "status", "TODO").andExpect(status().isForbidden());
        // Reopened by the owner it needs somebody who may work on it
        actAs(owner, MANAGE);
        send("PATCH", "/tasks/" + task + "/status", "status", "TODO").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignee").isEmpty());
    }

    @Test
    void milestonesShowTheirProgress() throws Exception {
        String url = "/projects/" + project + "/milestones";
        long late = created(send("POST", url, "name", "Beta", "dueDate", "2026-01-10"));
        long later = created(send("POST", url, "name", "Launch", "dueDate", "2099-01-10"));
        long done = created(send("POST", tasks(), "title", "Done", "milestoneId", late));
        send("PATCH", "/tasks/" + done + "/status", "status", "DONE").andExpect(status().isOk());
        created(send("POST", tasks(), "title", "Open", "milestoneId", late));
        send("GET", url).andExpect(jsonPath("$.data.items[*].name", contains("Beta", "Launch")))
                .andExpect(jsonPath("$.data.items[0].totalTasks").value(2))
                .andExpect(jsonPath("$.data.items[0].doneTasks").value(1))
                .andExpect(jsonPath("$.data.items[0].overdue").value(true));
        send("GET", tasks() + "?milestoneId=" + late).andExpect(jsonPath("$.data.totalItems").value(2));

        send("PATCH", "/milestones/" + late + "/completed", "completed", true).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completed").value(true))
                .andExpect(jsonPath("$.data.overdue").value(false));
        send("GET", url + "?completed=false").andExpect(jsonPath("$.data.items[*].name", contains("Launch")));
        send("PUT", "/milestones/" + later, "name", "Go live").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dueDate").isEmpty());

        send("DELETE", "/milestones/" + late).andExpect(status().isOk());
        send("GET", "/tasks/" + done).andExpect(status().isOk()).andExpect(jsonPath("$.data.milestone").isEmpty());
        send("DELETE", "/milestones/" + late).andExpect(status().isNotFound());
    }

    @Test
    void aTaskCannotUseTheMilestoneOfAnotherProject() throws Exception {
        long other = created(send("POST", "/projects", "name", "Other"));
        long milestone = created(send("POST", "/projects/" + other + "/milestones", "name", "M"));
        send("POST", tasks(), "title", "T", "milestoneId", milestone).andExpect(status().isNotFound());
    }

    @Test
    void copiesAProjectWithMovedDates() throws Exception {
        long milestone = created(send("POST", "/projects/" + project + "/milestones", "name", "Beta",
                "dueDate", "2026-01-10"));
        long task = created(send("POST", tasks(), "title", "Build", "priority", "HIGH", "assigneeId", lead.getId(),
                "dueDate", "2026-01-05", "milestoneId", milestone));
        send("PATCH", "/tasks/" + task + "/status", "status", "DONE").andExpect(status().isOk());
        users.findById(viewer.getId()).orElseThrow().setActive(false);
        users.flush();

        String answer = send("POST", "/projects/" + project + "/copy", "name", "Zq New", "startDate", "2027-01-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.project.endDate").value("2027-01-31"))
                .andExpect(jsonPath("$.data.project.status").value("PLANNED"))
                .andExpect(jsonPath("$.data.project.myRole").value("OWNER"))
                .andExpect(jsonPath("$.data.tasks").value(1)).andExpect(jsonPath("$.data.members").value(1))
                .andExpect(jsonPath("$.data.skippedMembers[0].username").value("zq.viewer"))
                .andReturn().getResponse().getContentAsString();
        String copy = "/projects/" + json.readTree(answer).at("/data/project/id").asLong();
        send("GET", copy + "/tasks").andExpect(jsonPath("$.data.items[0].dueDate").value("2027-01-05"))
                .andExpect(jsonPath("$.data.items[0].status").value("TODO"))
                .andExpect(jsonPath("$.data.items[0].priority").value("HIGH"))
                .andExpect(jsonPath("$.data.items[0].assignee").isEmpty())
                .andExpect(jsonPath("$.data.items[0].milestone.name").value("Beta"));
        send("GET", copy + "/milestones").andExpect(jsonPath("$.data.items[0].dueDate").value("2027-01-10"));
        send("GET", copy + "/members").andExpect(jsonPath("$.data.items[0].projectRole").value("LEAD"));

        send("POST", "/projects/" + project + "/copy", "name", "Bare", "includeMembers", false, "includeTasks",
                false).andExpect(status().isCreated()).andExpect(jsonPath("$.data.tasks").value(0))
                .andExpect(jsonPath("$.data.members").value(0))
                .andExpect(jsonPath("$.data.project.endDate").isEmpty());
        send("POST", "/projects/" + project + "/copy", "name", "x", "startDate", "+999999999-01-01")
                .andExpect(status().isBadRequest());
        actAs(user("stranger", owner.getRole()), MANAGE);
        send("POST", "/projects/" + project + "/copy", "name", "x").andExpect(status().isForbidden());
    }
}
