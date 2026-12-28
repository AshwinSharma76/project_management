package com.example.project_management_backend.feature.dashboard.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.attendance.repository.AttendanceRepository;
import com.example.project_management_backend.feature.attendance.service.AttendanceRules;
import com.example.project_management_backend.feature.leave.service.WorkCalendar;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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
class DashboardApiTest {

    private static final Set<String> VIEW = Set.of("PROJECT_VIEW", "TASK_VIEW");

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;
    @Autowired TaskRepository tasks;
    @Autowired AttendanceRepository attendance;
    @Autowired AttendanceRules rules;
    @Autowired WorkCalendar calendar;
    @Autowired JdbcTemplate jdbc;
    @Value("${app.time-zone}") ZoneId zone;
    @MockitoBean CurrentActorProvider actorProvider;

    User owner;
    User member;
    User outsider;
    Project project;
    Project archived;

    @BeforeEach
    void setUp() {
        Role role = roles.saveAndFlush(new Role("Test Da Role", null, 4));
        owner = user("owner", role);
        member = user("member", role);
        outsider = user("outsider", role);
        project = project(owner, ProjectStatus.ACTIVE);
        project(outsider, ProjectStatus.PLANNED);
        members.saveAndFlush(new ProjectMember(project, member));
        LocalDate today = LocalDate.now(zone);
        task(project, member, TaskStatus.TODO, today.minusDays(1));
        task(project, member, TaskStatus.IN_PROGRESS, today);
        task(project, owner, TaskStatus.IN_REVIEW, today.plusDays(7));
        task(project, null, TaskStatus.TODO, today.plusDays(8));
        task(project, null, TaskStatus.TODO, null);
        task(project, member, TaskStatus.DONE, today.minusDays(5));

        archived = project(owner, ProjectStatus.ACTIVE);
        members.saveAndFlush(new ProjectMember(archived, member));
        task(archived, member, TaskStatus.TODO, today.minusDays(1));
        archived.setArchived(true);
        projects.saveAndFlush(archived);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private Project project(User owner, ProjectStatus status) {
        return projects.saveAndFlush(new Project("Zq Project", null, owner, null, null, status));
    }

    private void task(Project project, User assignee, TaskStatus status, LocalDate due) {
        Task task = new Task(project, owner, "Zq", null, TaskPriority.LOW, assignee, due);
        task.changeStatus(status);
        tasks.saveAndFlush(task);
    }

    private ResultActions as(User user, Set<String> permissions, String path) throws Exception {
        when(actorProvider.current()).thenReturn(new Actor(user.getId(), user.getRole().getLevel(), permissions));
        return mvc.perform(get(path));
    }

    private static String summary(Project project) {
        return "/api/v1/projects/" + project.getId() + "/summary";
    }

    @Test
    void countsProjectsAllTasksAndMyTasks() throws Exception {
        as(member, VIEW, "/api/v1/dashboard").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projects.total").value(1))
                .andExpect(jsonPath("$.data.projects.byStatus.ACTIVE").value(1))
                .andExpect(jsonPath("$.data.projects.byStatus.PLANNED").value(0))
                .andExpect(jsonPath("$.data.tasks.total").value(6))
                .andExpect(jsonPath("$.data.tasks.open").value(5))
                .andExpect(jsonPath("$.data.tasks.overdue").value(1))
                .andExpect(jsonPath("$.data.tasks.dueSoon").value(2))
                .andExpect(jsonPath("$.data.tasks.byStatus.TODO").value(3))
                .andExpect(jsonPath("$.data.myTasks.total").value(3))
                .andExpect(jsonPath("$.data.myTasks.open").value(2))
                .andExpect(jsonPath("$.data.myTasks.overdue").value(1))
                .andExpect(jsonPath("$.data.myTasks.dueSoon").value(1))
                .andExpect(jsonPath("$.data.myTasks.byStatus.IN_REVIEW").value(0));
    }

    @Test
    void otherPeoplesProjectsAreNotCounted() throws Exception {
        as(outsider, VIEW, "/api/v1/dashboard")
                .andExpect(jsonPath("$.data.projects.total").value(1))
                .andExpect(jsonPath("$.data.tasks.total").value(0))
                .andExpect(jsonPath("$.data.tasks.overdue").value(0));
    }

    @Test
    void missingPermissionsEmptyTheSectionInsteadOfFailing() throws Exception {
        as(owner, Set.of("PROJECT_VIEW"), "/api/v1/dashboard").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projects.total").value(1))
                .andExpect(jsonPath("$.data.tasks").isEmpty())
                .andExpect(jsonPath("$.data.myTasks").isEmpty());
        as(owner, Set.of(), "/api/v1/dashboard").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projects").isEmpty());
    }

    private Attendance attendance(User user, LocalDate date, DayStatus status, WorkMode mode, Instant in) {
        Attendance day = rules.newDay(user, date, in, mode);
        day.mark(status);
        rules.calculate(day);
        return attendance.saveAndFlush(day);
    }

    @Test
    void showsWhoIsHereToday() throws Exception {
        LocalDate today = LocalDate.now(zone);
        User boss = user("boss", roles.saveAndFlush(new Role("Test Da Boss", null, 3)));
        jdbc.update("delete from holidays where holiday_date = ?", today);
        attendance(owner, today, DayStatus.PRESENT, WorkMode.HOME, null);
        attendance(member, today, DayStatus.LEAVE, WorkMode.OFFICE, null);
        Set<String> view = Set.of("ATTENDANCE_VIEW");
        boolean weekend = calendar.isWeekend(today);
        as(boss, view, "/api/v1/dashboard").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projects").isEmpty())
                .andExpect(jsonPath("$.data.pendingApprovals").isEmpty())
                .andExpect(jsonPath("$.data.attendanceToday.date").value(today.toString()))
                .andExpect(jsonPath("$.data.attendanceToday.byStatus.PRESENT").value(1))
                .andExpect(jsonPath("$.data.attendanceToday.byStatus.LEAVE").value(1))
                .andExpect(jsonPath("$.data.attendanceToday.byStatus.ABSENT").value(0))
                .andExpect(jsonPath("$.data.attendanceToday.fromHome").value(1));
        String day = "/api/v1/attendance/day?search=zq&";
        as(boss, view, day).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.items[0].user.id").value(member.getId()))
                .andExpect(jsonPath("$.data.items[0].status").value("LEAVE"))
                .andExpect(jsonPath("$.data.items[0].workMode").isEmpty())
                .andExpect(jsonPath("$.data.items[1].status").value(weekend ? "WEEKEND" : null));
        as(boss, view, day + "status=PRESENT").andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].user.id").value(owner.getId()))
                .andExpect(jsonPath("$.data.items[0].workMode").value("HOME"));
        as(boss, view, day + "notRecorded=true").andExpect(jsonPath("$.data.totalItems").value(weekend ? 0 : 1));
        as(boss, view, day + "sort=user,desc&size=2&page=1").andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.items[0].user.id").value(member.getId()));
        for (String sort : new String[] {"status,desc", "checkInAt", "lateMinutes,desc"}) {
            as(boss, view, day + "sort=" + sort).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items", hasSize(3)));
        }
        as(boss, view, day + "sort=password").andExpect(status().isBadRequest());
        as(boss, view, day + "date=2001-01-01").andExpect(jsonPath("$.data.totalItems").value(0));
        as(boss, Set.of(), day).andExpect(status().isForbidden());
        as(owner, view, day).andExpect(jsonPath("$.data.totalItems").value(0));
    }

    @Test
    void countsWhatWaitsForADecision() throws Exception {
        User boss = user("boss", roles.saveAndFlush(new Role("Test Da Boss", null, 3)));
        jdbc.update("update users set manager_id = ? where id = ?", boss.getId(), member.getId());
        for (User user : new User[] {member, owner}) {
            jdbc.update("insert into attendance_corrections (user_id, work_date, check_in_at, check_out_at, work_mode, "
                    + "reason, status, created_at) values (?, current_date, now() - interval '1 hour', now(), 'OFFICE', 'x', 'PENDING', now())",
                    user.getId());
        }
        as(boss, Set.of("ATTENDANCE_APPROVE"), "/api/v1/dashboard")
                .andExpect(jsonPath("$.data.attendanceToday").isEmpty())
                .andExpect(jsonPath("$.data.pendingApprovals.corrections").value(1))
                .andExpect(jsonPath("$.data.pendingApprovals.leave").isEmpty())
                .andExpect(jsonPath("$.data.pendingApprovals.total").value(1));
        as(boss, Set.of("ATTENDANCE_APPROVE", "ATTENDANCE_MANAGE", "LEAVE_APPROVE"), "/api/v1/dashboard")
                .andExpect(jsonPath("$.data.pendingApprovals.corrections").value(2))
                .andExpect(jsonPath("$.data.pendingApprovals.leave").value(0));
    }

    @Test
    void summaryShowsProgressAndWorkload() throws Exception {
        as(member, VIEW, summary(project)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.progressPercent").value(16))
                .andExpect(jsonPath("$.data.tasks.total").value(6))
                .andExpect(jsonPath("$.data.workload", hasSize(3)))
                .andExpect(jsonPath("$.data.workload[0].assignee").isEmpty())
                .andExpect(jsonPath("$.data.workload[0].open").value(2))
                .andExpect(jsonPath("$.data.workload[1].assignee.id").value(member.getId()))
                .andExpect(jsonPath("$.data.workload[1].total").value(3))
                .andExpect(jsonPath("$.data.workload[1].open").value(2))
                .andExpect(jsonPath("$.data.workload[1].overdue").value(1))
                .andExpect(jsonPath("$.data.workload[2].assignee.id").value(owner.getId()));
        as(owner, VIEW, summary(archived)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.archived").value(true));
    }

    @Test
    void summaryOfAProjectWithoutTasks() throws Exception {
        as(outsider, VIEW, summary(project(outsider, ProjectStatus.PLANNED))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.progressPercent").value(0))
                .andExpect(jsonPath("$.data.workload", hasSize(0)));
    }

    @Test
    void summaryNeedsAccessAndPermission() throws Exception {
        as(outsider, VIEW, summary(project)).andExpect(status().isForbidden());
        as(owner, Set.of("PROJECT_VIEW"), summary(project)).andExpect(status().isForbidden());
        as(owner, VIEW, "/api/v1/projects/-1/summary").andExpect(status().isNotFound());
    }
}
