package com.example.project_management_backend.feature.task.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.example.project_management_backend.feature.comment.repository.TaskCommentRepository;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.task.enums.TaskPriority;
import com.example.project_management_backend.feature.task.enums.TaskStatus;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Tasks and their comments. Runs against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class TaskApiTest {

    private static final Set<String> MEMBER = Set.of("PROJECT_VIEW", "TASK_VIEW", "TASK_STATUS", "TASK_COMMENT");
    private static final Set<String> MANAGER = with(MEMBER,
            "PROJECT_UPDATE", "PROJECT_MEMBER_MANAGE", "TASK_CREATE", "TASK_UPDATE");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;
    @Autowired TaskRepository tasks;
    @Autowired TaskCommentRepository comments;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean CurrentActorProvider actorProvider;

    User admin;
    User manager;
    User otherManager;
    User member;
    User colleague;
    User outsider;
    Project project;
    Task task;

    @BeforeEach
    void setUp() {
        Role adminRole = roles.saveAndFlush(new Role("Test Ta Admin", null, 2));
        Role managerRole = roles.saveAndFlush(new Role("Test Ta Manager", null, 3));
        Role memberRole = roles.saveAndFlush(new Role("Test Ta Member", null, 4));
        admin = user("admin", adminRole);
        manager = user("manager", managerRole);
        otherManager = user("other", managerRole);
        member = user("member", memberRole);
        colleague = user("colleague", memberRole);
        outsider = user("outsider", memberRole);
        project = project(manager);
        join(project, member);
        join(project, colleague);
        task = task(project, "Zq Task", member, null);
        actAs(manager, MANAGER);
    }

    private static Set<String> with(Set<String> base, String... more) {
        Set<String> all = new HashSet<>(base);
        all.addAll(Set.of(more));
        return all;
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private Project project(User owner) {
        return projects.saveAndFlush(new Project("Zq Project", null, owner, null, null, ProjectStatus.ACTIVE));
    }

    private void join(Project project, User user) {
        members.saveAndFlush(new ProjectMember(project, user));
    }

    private Task task(Project project, String title, User assignee, LocalDate due) {
        return tasks.saveAndFlush(new Task(project, manager, title, null, TaskPriority.MEDIUM, assignee, due));
    }

    private void archive() {
        project.setArchived(true);
        projects.saveAndFlush(project);
    }

    private void actAs(User user, Set<String> permissions) {
        when(actorProvider.current()).thenReturn(new Actor(user.getId(), user.getRole().getLevel(), permissions));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private String projectTasks() {
        return "/api/v1/projects/" + project.getId() + "/tasks";
    }

    private static String url(Task task) {
        return "/api/v1/tasks/" + task.getId();
    }

    private ResultActions setStatus(String status) throws Exception {
        return send(patch(url(task) + "/status"), Map.of("status", status));
    }

    private ResultActions comment(String text) throws Exception {
        return send(post(url(task) + "/comments"), Map.of("text", text));
    }

    private Task reload(Task task) {
        return tasks.findWithDetailsById(task.getId()).orElseThrow();
    }

    @Test
    void createsTaskWithDefaults() throws Exception {
        send(post(projectTasks()), Map.of("title", " Zq New "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Zq New"))
                .andExpect(jsonPath("$.data.status").value("TODO"))
                .andExpect(jsonPath("$.data.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.data.assignee").isEmpty())
                .andExpect(jsonPath("$.data.createdBy.id").value(manager.getId()))
                .andExpect(jsonPath("$.data.project.id").value(project.getId()));
    }

    @Test
    void assigneeMustBeActiveOwnerOrTeamMember() throws Exception {
        for (User allowed : new User[] {member, manager}) {
            send(post(projectTasks()), Map.of("title", "Zq", "assigneeId", allowed.getId()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.assignee.id").value(allowed.getId()));
        }
        send(post(projectTasks()), Map.of("title", "Zq", "assigneeId", outsider.getId()))
                .andExpect(status().isConflict());
        send(post(projectTasks()), Map.of("title", "Zq", "assigneeId", -1)).andExpect(status().isNotFound());
        colleague.setActive(false);
        users.saveAndFlush(colleague);
        send(post(projectTasks()), Map.of("title", "Zq", "assigneeId", colleague.getId()))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidInput() throws Exception {
        send(post(projectTasks()), Map.of("title", " ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());
        send(post(projectTasks()), Map.of("title", "x".repeat(201))).andExpect(status().isBadRequest());
        send(post(projectTasks()), Map.of("title", "Zq", "priority", "URGENT")).andExpect(status().isBadRequest());
        send(post(projectTasks()), Map.of("title", "Zq", "dueDate", "31-12-2026")).andExpect(status().isBadRequest());
        setStatus("UNKNOWN").andExpect(status().isBadRequest());
        send(patch(url(task) + "/status"), Map.of()).andExpect(status().isBadRequest());
        mvc.perform(get(projectTasks()).param("status", "UNKNOWN")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tasks/my").param("size", "101")).andExpect(status().isBadRequest());
    }

    @Test
    void listFiltersAndSearches() throws Exception {
        Task done = task(project, "Zq 100% ready", colleague, null);
        done.changeStatus(TaskStatus.DONE);
        tasks.saveAndFlush(done);
        mvc.perform(get(projectTasks())).andExpect(jsonPath("$.data.items[*].title",
                contains("Zq 100% ready", "Zq Task")));
        for (String[] filter : new String[][] {{"status", "DONE"}, {"search", "100%"},
                {"assigneeId", colleague.getId().toString()}}) {
            mvc.perform(get(projectTasks()).param(filter[0], filter[1]))
                    .andExpect(jsonPath("$.data.items[*].title", contains("Zq 100% ready")));
        }
        mvc.perform(get(projectTasks()).param("priority", "HIGH")).andExpect(jsonPath("$.data.items", hasSize(0)));
    }

    @Test
    void myTasksAreSortedByDueDateAndLeaveOutWhatICannotOpen() throws Exception {
        task(project, "Zq Late", member, LocalDate.of(2027, 5, 1));
        task(project, "Zq Soon", member, LocalDate.of(2027, 1, 1));
        task(project, "Zq Colleague", colleague, null);
        task(project(otherManager), "Zq Left team", member, null);
        actAs(member, MEMBER);
        mvc.perform(get("/api/v1/tasks/my")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].title", contains("Zq Soon", "Zq Late", "Zq Task")));
        mvc.perform(get("/api/v1/tasks/my").param("status", "DONE"))
                .andExpect(jsonPath("$.data.items", hasSize(0)));
        archive();
        mvc.perform(get("/api/v1/tasks/my")).andExpect(jsonPath("$.data.items", hasSize(0)));
    }

    @Test
    void updateReplacesFieldsAndKeepsPriorityWhenLeftOut() throws Exception {
        task.update("Zq Task", "old", TaskPriority.HIGH, member, LocalDate.of(2027, 1, 1));
        tasks.saveAndFlush(task);
        send(put(url(task)), Map.of("title", "Zq Changed")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Zq Changed"))
                .andExpect(jsonPath("$.data.priority").value("HIGH"))
                .andExpect(jsonPath("$.data.description").isEmpty())
                .andExpect(jsonPath("$.data.dueDate").isEmpty())
                .andExpect(jsonPath("$.data.assignee").isEmpty());
        send(put(url(task)), Map.of("title", "Zq", "assigneeId", outsider.getId())).andExpect(status().isConflict());
    }

    @Test
    void taskOfADeactivatedAssigneeStaysEditable() throws Exception {
        member.setActive(false);
        users.saveAndFlush(member);
        send(put(url(task)), Map.of("title", "Zq", "assigneeId", member.getId())).andExpect(status().isOk());
    }

    @Test
    void onlyAssigneeOrOwnerChangesTheStatus() throws Exception {
        actAs(member, MEMBER);
        setStatus("IN_PROGRESS").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));
        actAs(colleague, MEMBER);
        setStatus("DONE").andExpect(status().isForbidden());
        actAs(manager, MANAGER);
        setStatus("DONE").andExpect(status().isOk());
        actAs(admin, with(MANAGER, "PROJECT_VIEW_ALL"));
        setStatus("TODO").andExpect(status().isOk());
    }

    @Test
    void teamMembersCannotManageTasks() throws Exception {
        // Even with the permissions, only the project owner manages
        actAs(member, MANAGER);
        send(post(projectTasks()), Map.of("title", "Zq")).andExpect(status().isForbidden());
        send(put(url(task)), Map.of("title", "Zq")).andExpect(status().isForbidden());
    }

    @Test
    void outsidersSeeNothing() throws Exception {
        // Being the assignee does not help once somebody is out of the project
        Task stale = task(project, "Zq Stale", outsider, null);
        actAs(outsider, MANAGER);
        mvc.perform(get(projectTasks())).andExpect(status().isForbidden());
        mvc.perform(get(url(stale))).andExpect(status().isForbidden());
        mvc.perform(get(url(stale) + "/comments")).andExpect(status().isForbidden());
        send(patch(url(stale) + "/status"), Map.of("status", "DONE")).andExpect(status().isForbidden());
        comment("hi").andExpect(status().isForbidden());
    }

    @Test
    void everyActionNeedsItsPermission() throws Exception {
        actAs(manager, Set.of("PROJECT_VIEW"));
        send(post(projectTasks()), Map.of("title", "Zq")).andExpect(status().isForbidden());
        send(put(url(task)), Map.of("title", "Zq")).andExpect(status().isForbidden());
        setStatus("DONE").andExpect(status().isForbidden());
        comment("hi").andExpect(status().isForbidden());
        for (String path : new String[] {projectTasks(), "/api/v1/tasks/my", url(task), url(task) + "/comments"}) {
            mvc.perform(get(path)).andExpect(status().isForbidden());
        }
    }

    @Test
    void archivedProjectIsReadOnly() throws Exception {
        archive();
        send(post(projectTasks()), Map.of("title", "Zq")).andExpect(status().isConflict());
        send(put(url(task)), Map.of("title", "Zq")).andExpect(status().isConflict());
        setStatus("DONE").andExpect(status().isConflict());
        comment("hi").andExpect(status().isConflict());
        mvc.perform(get(url(task))).andExpect(status().isOk());
        mvc.perform(get(url(task) + "/comments")).andExpect(status().isOk());
    }

    @Test
    void leavingTheTeamUnassignsOpenTasksOnly() throws Exception {
        Task done = task(project, "Zq Done", member, null);
        done.changeStatus(TaskStatus.DONE);
        tasks.saveAndFlush(done);
        Task others = task(project, "Zq Others", colleague, null);
        mvc.perform(delete("/api/v1/projects/" + project.getId() + "/members/" + member.getId()))
                .andExpect(status().isOk());
        assertThat(reload(task).getAssignee()).isNull();
        assertThat(reload(done).isAssignedTo(member.getId())).isTrue();
        assertThat(reload(others).isAssignedTo(colleague.getId())).isTrue();
    }

    @Test
    void formerOwnerKeepsTasksOnlyAsATeamMember() throws Exception {
        Task owned = task(project, "Zq Owner", manager, null);
        actAs(admin, with(MANAGER, "PROJECT_VIEW_ALL"));
        String url = "/api/v1/projects/" + project.getId();
        join(project, manager);
        send(put(url), Map.of("name", "Zq", "ownerId", otherManager.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.owner.id").value(otherManager.getId()));
        assertThat(reload(owned).isAssignedTo(manager.getId())).isTrue();

        Task second = task(projects.findById(project.getId()).orElseThrow(), "Zq Second", otherManager, null);
        send(put(url), Map.of("name", "Zq", "ownerId", manager.getId())).andExpect(status().isOk());
        assertThat(reload(second).getAssignee()).isNull();
    }

    @Test
    void teamCommentsOnATask() throws Exception {
        actAs(colleague, MEMBER);
        comment(" First ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.text").value("First"))
                .andExpect(jsonPath("$.data.author.id").value(colleague.getId()));
        actAs(manager, MANAGER);
        comment("Second").andExpect(status().isCreated());
        mvc.perform(get(url(task) + "/comments")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].text", contains("First", "Second")))
                .andExpect(jsonPath("$.data.totalItems").value(2));
        comment(" ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.text").exists());
        comment("x".repeat(2001)).andExpect(status().isBadRequest());
        assertThat(comments.count()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void unknownTaskOrProjectIsNotFound() throws Exception {
        mvc.perform(get("/api/v1/tasks/-1")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tasks/-1/comments")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/projects/-1/tasks")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tasks/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void editDoesNotUndoASimultaneousStatusChange() throws Exception {
        // Changed behind the back of the loaded task, as another request would do
        jdbc.update("update tasks set status = 'DONE' where id = ?", task.getId());
        send(put(url(task)), Map.of("title", "Zq Edited")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select status from tasks where id = ?", String.class, task.getId()))
                .isEqualTo("DONE");
    }

    @Test
    void valueTheDatabaseCannotStoreIsABadRequest() throws Exception {
        send(post(projectTasks()), Map.of("title", "a\0b")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A value contains unsupported characters or is out of range"));
    }
}
