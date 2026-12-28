package com.example.project_management_backend.feature.notification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.mail.EmailDispatcher;
import com.example.project_management_backend.common.mail.MailService;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.job.service.JobService;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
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
class NotificationChannelTest {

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

    @MockitoBean MailService mail;
    @Autowired JdbcTemplate jdbc;
    @Autowired EmailDispatcher dispatcher;
    @Autowired JobService jobs;
    @Autowired PermissionRepository permissionRepository;
    @Autowired EntityManager entityManager;

    private static final String[] ALL = {"PROJECT_VIEW", "PROJECT_CREATE", "PROJECT_MEMBER_MANAGE", "TASK_VIEW",
        "TASK_CREATE", "TASK_STATUS"};

    User owner;
    User ravi;
    long project;

    @BeforeEach
    void setUp() throws Exception {
        when(mail.isConfigured()).thenReturn(true);
        jdbc.update("delete from email_outbox");
        owner = user("owner", roles.saveAndFlush(new Role("Test Ch High", null, 30)));
        ravi = user("ravi", roles.saveAndFlush(new Role("Test Ch Low", null, 40)));
        actAs(owner, ALL);
        project = created(send("POST", "/projects", "name", "Zq"));
        send("POST", "/projects/" + project + "/members", "userIds", List.of(ravi.getId()))
                .andExpect(status().isOk());
    }

    private long assign(String title, LocalDate due) throws Exception {
        actAs(owner, ALL);
        return created(send("POST", "/projects/" + project + "/tasks", "title", title, "assigneeId", ravi.getId(),
                "dueDate", due == null ? null : due.toString()));
    }

    private int emails() {
        return jdbc.queryForObject("select count(*) from email_outbox where recipient = 'zq.ravi@example.com'",
                Integer.class);
    }

    private void prefer(boolean inApp, boolean email) throws Exception {
        actAs(ravi, ALL);
        send("PUT", "/notifications/preferences", "preferences",
                List.of(Map.of("type", "TASK_ASSIGNED", "inApp", inApp, "email", email))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.preferences[0].inApp").value(inApp))
                .andExpect(jsonPath("$.data.preferences[0].email").value(email));
    }

    private void expectInBell(int count) throws Exception {
        actAs(ravi, ALL);
        send("GET", "/notifications/unread-count").andExpect(jsonPath("$.data.count").value(count));
    }

    @Test
    void everyChannelCanBeSwitchedOff() throws Exception {
        assign("Both", null);
        expectInBell(1);
        assertThat(emails()).isEqualTo(1);
        prefer(true, false);
        assign("Bell only", null);
        expectInBell(2);
        assertThat(emails()).isEqualTo(1);
        prefer(false, true);
        assign("Email only", null);
        expectInBell(2);
        assertThat(emails()).isEqualTo(2);
        prefer(false, false);
        assign("Nothing", null);
        expectInBell(2);
        assertThat(emails()).isEqualTo(2);
        when(mail.isConfigured()).thenReturn(false);
        prefer(true, true);
        assign("No mail server", null);
        assertThat(emails()).isEqualTo(2);
        send("GET", "/notifications/preferences").andExpect(jsonPath("$.data.emailAvailable").value(false));
        send("PUT", "/notifications/preferences", "preferences", List.of(Map.of("type", "TASK_ASSIGNED")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anEmailWaitsUntilTheServerTakesIt() throws Exception {
        assign("Line\nbreak", null);
        doThrow(new MailSendException("down")).when(mail).send(any(), any(), any());
        dispatcher.sendWaiting();
        dispatcher.sendWaiting(); // not due yet
        verify(mail, times(1)).send(any(), any(), any());
        assertThat(emails()).isEqualTo(1);
        jdbc.update("update email_outbox set next_attempt_at = now()");
        org.mockito.Mockito.reset(mail);
        when(mail.isConfigured()).thenReturn(true);
        dispatcher.sendWaiting();
        verify(mail).send(eq("zq.ravi@example.com"), eq("Zq owner assigned you a task: Line break"),
                contains("Project: Zq"));
        assertThat(emails()).isZero();
    }

    @Test
    void aMentionThatComesBackSendsNoSecondEmail() throws Exception {
        long task = assign("T", null);
        actAs(ravi, ALL);
        send("PUT", "/notifications/preferences", "preferences",
                List.of(Map.of("type", "COMMENT_MENTION", "inApp", false, "email", true))).andExpect(status().isOk());
        int before = emails();
        actAs(owner, "PROJECT_VIEW", "TASK_VIEW", "TASK_COMMENT");
        long comment = created(send("POST", "/tasks/" + task + "/comments", "text", "x",
                "mentionedUserIds", List.of(ravi.getId())));
        assertThat(emails()).isEqualTo(before + 1);
        send("PUT", "/comments/" + comment, "text", "y").andExpect(status().isOk());
        send("PUT", "/comments/" + comment, "text", "x", "mentionedUserIds", List.of(ravi.getId()))
                .andExpect(status().isOk());
        assertThat(emails()).isEqualTo(before + 1);
    }

    @Test
    void emailsThatWereNotTriedLoseNoAttempt() throws Exception {
        for (int i = 0; i < 5; i++) {
            assign("Mail " + i, null);
        }
        doThrow(new MailSendException("down")).when(mail).send(any(), any(), any());
        dispatcher.sendWaiting();
        verify(mail, times(3)).send(any(), any(), any());
        assertThat(jdbc.queryForList("select attempts from email_outbox order by id", Integer.class))
                .containsExactly(1, 1, 1, 0, 0);
    }

    @Test
    void givesUpAfterFiveAttempts() throws Exception {
        assign("Never", null);
        doThrow(new MailSendException("down")).when(mail).send(any(), any(), any());
        for (int i = 0; i < 6; i++) {
            jdbc.update("update email_outbox set next_attempt_at = now()");
            dispatcher.sendWaiting();
        }
        verify(mail, times(5)).send(any(), any(), any());
        assertThat(emails()).isZero();
    }

    @Test
    void remindsOnceOfEachDueDate() throws Exception {
        LocalDate today = LocalDate.of(2090, 5, 10); // no other run is later
        long tomorrow = assign("Tomorrow", today.plusDays(1));
        assign("Later", today.plusDays(2));
        long done = assign("Done", today.plusDays(1));
        send("PATCH", "/tasks/" + done + "/status", "status", "DONE").andExpect(status().isOk());
        jobs.sendReminders(today);
        jobs.sendReminders(today);
        actAs(ravi, ALL);
        send("GET", "/notifications?type=TASK_DUE_SOON").andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].actor").isEmpty())
                .andExpect(jsonPath("$.data.items[0].task.id").value(tomorrow));
        send("GET", "/notifications?search=tomorrow&sort=actor").andExpect(jsonPath("$.data.totalItems").value(2));
        jobs.sendReminders(today.plusDays(1));
        send("GET", "/notifications?type=TASK_DUE_SOON").andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.items[0].task.title").value("Later"));
    }

    @Test
    void everyUserChoosesWhenToBeReminded() throws Exception {
        LocalDate today = LocalDate.of(2090, 5, 10);
        assign("In five days", today.plusDays(5));
        assign("In six days", today.plusDays(6));
        actAs(ravi, ALL);
        send("GET", "/notifications/preferences").andExpect(jsonPath("$.data.taskReminderDays").value(1));
        send("PUT", "/notifications/preferences", "taskReminderDays", 5).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.taskReminderDays").value(5))
                .andExpect(jsonPath("$.data.preferences[0].inApp").value(true));
        prefer(true, false); // keeps the days
        send("GET", "/notifications/preferences").andExpect(jsonPath("$.data.taskReminderDays").value(5));
        jobs.sendReminders(today);
        send("GET", "/notifications?type=TASK_DUE_SOON").andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].task.title").value("In five days"));
        send("PUT", "/notifications/preferences", "taskReminderDays", 0).andExpect(status().isOk());
        jobs.sendReminders(today.plusDays(5)); // tomorrow is too early now
        send("GET", "/notifications?type=TASK_DUE_SOON").andExpect(jsonPath("$.data.totalItems").value(1));
        jobs.sendReminders(today.plusDays(6));
        send("GET", "/notifications?type=TASK_DUE_SOON").andExpect(jsonPath("$.data.totalItems").value(2));
        for (Object days : new Object[] {-1, 31, "x"}) {
            send("PUT", "/notifications/preferences", "taskReminderDays", days).andExpect(status().isBadRequest());
        }
        send("PUT", "/notifications/preferences").andExpect(status().isBadRequest());
        send("PUT", "/notifications/preferences", "preferences", List.of()).andExpect(status().isBadRequest());
    }

    private User managerOfRavi(String... permissions) {
        Role role = new Role("Test Ch Manager", null, 35);
        role.getPermissions().addAll(permissionRepository.findAll().stream()
                .filter(p -> Set.of(permissions).contains(p.getCode())).toList());
        User manager = user("manager", roles.saveAndFlush(role));
        jdbc.update("update users set manager_id = ? where id = ?", manager.getId(), ravi.getId());
        entityManager.flush();
        entityManager.clear();
        return manager;
    }

    private void expectAlerts(User user, String type, int count) throws Exception {
        actAs(user, ALL);
        send("GET", "/notifications?type=" + type).andExpect(jsonPath("$.data.totalItems").value(count));
    }

    @Test
    void aLateTaskIsToldToTheAssigneeAndTheManagerOnce() throws Exception {
        LocalDate today = LocalDate.of(2090, 5, 10);
        long late = assign("Late", today.minusDays(1));
        assign("Late too", today.minusDays(9));
        assign("Due today", today);
        long done = assign("Done", today.minusDays(1));
        send("PATCH", "/tasks/" + done + "/status", "status", "DONE").andExpect(status().isOk());
        User manager = managerOfRavi("TASK_VIEW");
        actAs(owner, ALL);
        send("POST", "/projects/" + project + "/members", "userIds", List.of(manager.getId()))
                .andExpect(status().isOk());
        jdbc.update("delete from email_outbox");
        jobs.sendReminders(today);
        expectAlerts(ravi, "TASK_OVERDUE", 2);
        expectAlerts(ravi, "TEAM_TASK_OVERDUE", 0);
        expectAlerts(owner, "TEAM_TASK_OVERDUE", 0);
        expectAlerts(manager, "TASK_OVERDUE", 0);
        expectAlerts(manager, "TEAM_TASK_OVERDUE", 2);
        send("GET", "/notifications?type=TEAM_TASK_OVERDUE&search=ravi").andExpect(status().isOk());
        send("GET", "/notifications").andExpect(jsonPath("$.data.items[0].actor").isEmpty())
                .andExpect(jsonPath("$.data.items[0].task.assignee.id").value(ravi.getId()));
        assertThat(jdbc.queryForList("select subject from email_outbox where subject like '%late%' order by id",
                String.class)).containsExactly("Your tasks are late: 2", "Tasks of your team are late: 2");
        assertThat(jdbc.queryForObject("select body from email_outbox where subject like 'Tasks of%'", String.class))
                .contains("- Late (Zq), due 2090-05-09, Zq ravi");
        jobs.sendReminders(today.plusDays(1)); // only the one that was due yesterday is new
        expectAlerts(manager, "TEAM_TASK_OVERDUE", 3);
        jdbc.update("update tasks set due_date = ? where id = ?", today.plusDays(1), late);
        jobs.sendReminders(today.plusDays(2)); // a new due date that has passed as well
        expectAlerts(manager, "TEAM_TASK_OVERDUE", 4);
    }

    @Test
    void theOwnerHearsOfItWhenTheManagerCannotOpenTheProject() throws Exception {
        LocalDate today = LocalDate.of(2090, 5, 10);
        assign("Late", today.minusDays(1));
        User manager = managerOfRavi("TASK_VIEW");
        jobs.sendReminders(today);
        expectAlerts(manager, "TEAM_TASK_OVERDUE", 0);
        expectAlerts(owner, "TEAM_TASK_OVERDUE", 1);
        expectAlerts(ravi, "TASK_OVERDUE", 1);
    }

    @Test
    void manyLateTasksWithLongTitlesFitIntoOneEmail() throws Exception {
        LocalDate today = LocalDate.of(2090, 5, 10);
        for (int i = 0; i < 40; i++) {
            assign("x".repeat(198) + i, today.minusDays(1));
        }
        jdbc.update("delete from email_outbox");
        jobs.sendReminders(today);
        assertThat(jdbc.queryForList("select body from email_outbox", String.class)).hasSize(2)
                .allSatisfy(body -> assertThat(body).contains(" more"));
    }

    @Test
    void theDailyCallNeedsNoToken() throws Exception {
        send("GET", "/jobs/daily").andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
    }
}
