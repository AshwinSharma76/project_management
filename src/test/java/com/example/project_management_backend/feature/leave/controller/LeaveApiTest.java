package com.example.project_management_backend.feature.leave.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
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
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.repository.AttendanceRepository;
import com.example.project_management_backend.feature.attendance.service.AttendanceRules;
import com.example.project_management_backend.feature.leave.entity.LeaveType;
import com.example.project_management_backend.feature.leave.enums.HalfDay;
import com.example.project_management_backend.feature.leave.repository.LeaveTypeRepository;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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

/** Runs against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class LeaveApiTest {

    private static final String URL = "/api/v1/leaves";
    private static final Set<String> ADMIN =
            Set.of("LEAVE_APPROVE", "LEAVE_POLICY_MANAGE", "DEPARTMENT_MANAGE", "USER_UPDATE", "ATTENDANCE_VIEW");
    private static final Set<String> MANAGER = Set.of("LEAVE_APPROVE", "TASK_VIEW", "ATTENDANCE_VIEW");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PermissionRepository permissions;
    @Autowired LeaveTypeRepository types;
    @Autowired AttendanceRepository attendance;
    @Autowired AttendanceRules attendanceRules;
    @Autowired JdbcTemplate jdbc;
    @Value("${app.time-zone}") ZoneId zone;
    @MockitoBean CurrentActorProvider actorProvider;

    User admin;
    User manager;
    User otherManager;
    User member;
    User colleague;
    long department;
    long casual;
    long sick;
    long paid;
    long unpaid;
    LocalDate today;
    LocalDate monday;
    int year;

    @BeforeEach
    void setUp() throws Exception {
        Role memberRole = role("Test Lv Member", 40, Set.of());
        admin = user("admin", role("Test Lv Admin", 20, ADMIN));
        Role managerRole = role("Test Lv Manager", 30, MANAGER);
        manager = user("manager", managerRole);
        otherManager = user("other", managerRole);
        member = user("member", memberRole);
        colleague = user("colleague", memberRole);
        casual = type("Casual Leave");
        sick = type("Sick Leave");
        paid = type("Paid Leave");
        unpaid = type("Unpaid Leave");
        today = LocalDate.now(zone);
        // A Monday with two weeks behind it in the same year
        monday = today.plusDays(10).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        if (monday.plusDays(14).getYear() != monday.getYear()) {
            monday = LocalDate.of(monday.plusDays(14).getYear(), 1, 1)
                    .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        }
        year = monday.getYear();
        actAs(admin);
        department = created(send(post("/api/v1/departments"), Map.of("name", "Zq IT")));
        employ(member, department, manager, null);
        employ(colleague, department, manager, null);
    }

    private Role role(String name, int level, Set<String> codes) {
        Role role = new Role(name, null, level);
        role.addPermissions(permissions.findAll().stream().filter(p -> codes.contains(p.getCode())).toList());
        return roles.saveAndFlush(role);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    private long type(String name) {
        return types.findAllByOrderByIdAsc().stream().filter(t -> t.getName().equals(name)).findFirst()
                .orElseThrow().getId();
    }

    private void actAs(User user) {
        when(actorProvider.current()).thenReturn(Actor.from(user));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private long created(ResultActions result) throws Exception {
        String body = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/data/id").asLong();
    }

    private void employ(User user, Long departmentId, User boss, LocalDate joining) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("departmentId", departmentId);
        body.put("managerId", boss == null ? null : boss.getId());
        body.put("joiningDate", joining);
        actAs(admin);
        send(put("/api/v1/users/" + user.getId() + "/employment"), body).andExpect(status().isOk());
    }

    private void limits(Object... items) throws Exception {
        actAs(admin);
        send(put("/api/v1/departments/" + department + "/leave-limits"), Map.of("limits", List.of(items)))
                .andExpect(status().isOk());
    }

    private static Map<String, Object> dates(long type, LocalDate from, LocalDate to, String half) {
        Map<String, Object> body = new HashMap<>(Map.of("leaveTypeId", type, "startDate", from, "endDate", to,
                "reason", "Family"));
        body.put("halfDay", half);
        return body;
    }

    private ResultActions apply(User user, long type, LocalDate from, LocalDate to, String half) throws Exception {
        actAs(user);
        return send(post(URL), dates(type, from, to, half));
    }

    private long applied(User user, long type, LocalDate from, LocalDate to) throws Exception {
        return created(apply(user, type, from, to, null));
    }

    private ResultActions decide(User user, long id, String action) throws Exception {
        actAs(user);
        return send(patch(URL + "/" + id + "/" + action), Map.of("note", "ok"));
    }

    private void expectBalance(User user, long type, Double entitled, double used, double pending, Double remaining)
            throws Exception {
        actAs(user);
        String body = mvc.perform(get("/api/v1/leave-balances/my").param("year", "" + year)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        for (JsonNode balance : json.readTree(body).at("/data")) {
            if (balance.at("/leaveType/id").asLong() == type) {
                assertThat(balance.get("entitled").isNull() ? null : balance.get("entitled").asDouble())
                        .isEqualTo(entitled);
                assertThat(balance.get("used").asDouble()).isEqualTo(used);
                assertThat(balance.get("pending").asDouble()).isEqualTo(pending);
                assertThat(balance.get("remaining").isNull() ? null : balance.get("remaining").asDouble())
                        .isEqualTo(remaining);
                return;
            }
        }
        throw new AssertionError("no balance for type " + type);
    }

    @Test
    void approvedLeaveSkipsWeekendAndUsesBalance() throws Exception {
        actAs(member);
        send(post(URL + "/preview"), dates(casual, monday.plusDays(3), monday.plusDays(7), null))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.days").value(3.0))
                .andExpect(jsonPath("$.data.skipped", hasSize(2)))
                .andExpect(jsonPath("$.data.skipped[0].reason").value("Weekend"))
                .andExpect(jsonPath("$.data.balances[0].before").value(12.0))
                .andExpect(jsonPath("$.data.balances[0].after").value(9.0));
        expectBalance(member, casual, 12.0, 0, 0, 12.0);

        long id = applied(member, casual, monday.plusDays(3), monday.plusDays(7));
        expectBalance(member, casual, 12.0, 0, 3, 9.0);
        decide(manager, id, "approve").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.decidedBy.id").value(manager.getId()));
        expectBalance(member, casual, 12.0, 3, 0, 9.0);
        decide(manager, id, "reject").andExpect(status().isConflict());
    }

    @Test
    void rejectedAndCancelledLeaveGiveTheDaysBack() throws Exception {
        long rejected = applied(member, casual, monday, monday);
        actAs(manager);
        send(patch(URL + "/" + rejected + "/reject"), Map.of()).andExpect(status().isBadRequest());
        decide(manager, rejected, "reject").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.decisionNote").value("ok"));
        long approved = applied(member, casual, monday, monday);
        decide(manager, approved, "approve").andExpect(status().isOk());
        actAs(manager);
        mvc.perform(patch(URL + "/" + approved + "/cancel")).andExpect(status().isForbidden());
        actAs(member);
        mvc.perform(patch(URL + "/" + approved + "/cancel")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        mvc.perform(patch(URL + "/" + approved + "/cancel")).andExpect(status().isConflict());
        expectBalance(member, casual, 12.0, 0, 0, 12.0);
        mvc.perform(get(URL + "/my").param("status", "CANCELLED"))
                .andExpect(jsonPath("$.data.items[*].id", contains((int) approved)));
    }

    @Test
    void everyDepartmentHasItsOwnLimits() throws Exception {
        limits(Map.of("leaveTypeId", casual, "allowed", true, "daysPerYear", 2),
                Map.of("leaveTypeId", paid, "allowed", false));
        mvc.perform(get("/api/v1/departments/" + department + "/leave-limits"))
                .andExpect(jsonPath("$.data[?(@.leaveType.id == " + casual + ")].daysPerYear", contains(2)))
                .andExpect(jsonPath("$.data[?(@.leaveType.id == " + paid + ")].allowed", contains(false)))
                .andExpect(jsonPath("$.data[?(@.leaveType.id == " + sick + ")].isDefault", contains(true)));
        expectBalance(member, casual, 2.0, 0, 0, 2.0);
        expectBalance(member, sick, 6.0, 0, 0, 6.0);
        apply(member, casual, monday, monday.plusDays(2), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Not enough Casual Leave for " + year + ": 3.0 days needed, 2.0 left"));
        apply(member, paid, monday, monday, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Paid Leave is not available for your department"));

        employ(colleague, null, manager, null);
        expectBalance(colleague, casual, 12.0, 0, 0, 12.0);
        limits();
        expectBalance(member, casual, 12.0, 0, 0, 12.0);
    }

    @Test
    void lowerLimitKeepsLeaveButStopsNewOnes() throws Exception {
        long id = applied(member, casual, monday, monday.plusDays(4));
        decide(manager, id, "approve").andExpect(status().isOk());
        limits(Map.of("leaveTypeId", casual, "allowed", true, "daysPerYear", 3));
        expectBalance(member, casual, 3.0, 5, 0, 0.0);
        apply(member, casual, monday.plusDays(7), monday.plusDays(7), null).andExpect(status().isConflict());
    }

    @Test
    void joiningDuringTheYearGivesAShare() throws Exception {
        employ(member, department, manager, LocalDate.of(year, 7, 15));
        expectBalance(member, casual, 6.0, 0, 0, 6.0);
        expectBalance(member, paid, 7.5, 0, 0, 7.5);
        employ(member, department, manager, LocalDate.of(year - 1, 7, 15));
        expectBalance(member, casual, 12.0, 0, 0, 12.0);
        employ(member, department, manager, monday.plusDays(1));
        apply(member, casual, monday, monday, null).andExpect(status().isBadRequest());
    }

    @Test
    void adjustmentAddsAndTakesDays() throws Exception {
        limits(Map.of("leaveTypeId", paid, "allowed", false));
        String url = "/api/v1/leave-balances/" + member.getId() + "/adjustments";
        send(post(url), Map.of("leaveTypeId", paid, "days", 2, "year", year, "reason", "Bonus"))
                .andExpect(status().isCreated());
        send(post(url), Map.of("leaveTypeId", casual, "days", -1.5, "year", year, "reason", "Fix"))
                .andExpect(status().isCreated());
        send(post(url), Map.of("leaveTypeId", casual, "days", 0.3, "reason", "x")).andExpect(status().isBadRequest());
        send(post(url), Map.of("leaveTypeId", unpaid, "days", 1, "reason", "x")).andExpect(status().isConflict());
        expectBalance(member, casual, 12.0, 0, 0, 10.5);
        applied(member, paid, monday, monday.plusDays(1));
        apply(member, paid, monday.plusDays(2), monday.plusDays(2), null).andExpect(status().isConflict());
        actAs(manager);
        send(post(url), Map.of("leaveTypeId", casual, "days", 5, "reason", "x")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/leave-balances/" + member.getId())).andExpect(status().isOk());
        actAs(otherManager);
        mvc.perform(get("/api/v1/leave-balances/" + member.getId())).andExpect(status().isNotFound());
        actAs(admin);
        send(post("/api/v1/leave-balances/" + admin.getId() + "/adjustments"),
                Map.of("leaveTypeId", casual, "days", 5, "reason", "x")).andExpect(status().isForbidden());
    }

    @Test
    void unlimitedLeaveHasNoBalance() throws Exception {
        applied(member, unpaid, monday, monday.plusDays(11));
        expectBalance(member, unpaid, null, 0, 10, null);
    }

    @Test
    void halfDaysOverlapOnlyWithTheSameHalf() throws Exception {
        apply(member, casual, monday, monday, "FIRST_HALF").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.days").value(0.5));
        apply(member, casual, monday, monday, "FIRST_HALF").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You already have a leave on " + monday));
        apply(member, casual, monday, monday.plusDays(1), null).andExpect(status().isConflict());
        apply(member, sick, monday, monday, "SECOND_HALF").andExpect(status().isCreated());
        apply(member, casual, monday.plusDays(1), monday.plusDays(2), "FIRST_HALF")
                .andExpect(status().isBadRequest());
        apply(colleague, casual, monday, monday, null).andExpect(status().isCreated());
    }

    @Test
    void refusesImpossibleDates() throws Exception {
        apply(member, casual, monday, monday.minusDays(1), null).andExpect(status().isBadRequest());
        apply(member, casual, monday.plusDays(5), monday.plusDays(6), null).andExpect(status().isBadRequest());
        apply(member, casual, today.minusDays(1), today, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Casual Leave cannot start in the past"));
        apply(member, sick, today.minusDays(8), today, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Sick Leave can start at most 7 days ago"));
        apply(member, casual, monday, today.plusYears(1).plusDays(1), null).andExpect(status().isBadRequest());
        apply(member, -1, monday, monday, null).andExpect(status().isNotFound());
        actAs(member);
        send(post(URL), Map.of("leaveTypeId", casual, "startDate", monday, "endDate", monday))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.reason").exists());
    }

    @Test
    void holidayIsFreeAndGivesTheDayBack() throws Exception {
        long id = applied(member, casual, monday, monday.plusDays(1));
        actAs(admin);
        long holiday = created(send(post("/api/v1/holidays"), Map.of("date", monday, "name", "Zq Day")));
        send(post("/api/v1/holidays"), Map.of("date", monday, "name", "Again")).andExpect(status().isConflict());
        expectBalance(member, casual, 12.0, 0, 1, 11.0);
        mvc.perform(get(URL + "/" + id)).andExpect(jsonPath("$.data.leave.days").value(1.0));
        apply(member, casual, monday, monday, null).andExpect(status().isBadRequest());
        actAs(colleague);
        send(post(URL + "/preview"), dates(casual, monday, monday.plusDays(1), null))
                .andExpect(jsonPath("$.data.days").value(1.0))
                .andExpect(jsonPath("$.data.skipped[0].reason").value("Zq Day"));
        mvc.perform(delete("/api/v1/holidays/" + holiday)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/holidays").param("year", "" + year))
                .andExpect(jsonPath("$.data.items[*].name", hasItem("Zq Day")));
        actAs(admin);
        mvc.perform(delete("/api/v1/holidays/" + holiday)).andExpect(status().isOk());
    }

    @Test
    void onlyTheManagerAndAdministratorsDecide() throws Exception {
        long id = applied(member, casual, monday, monday);
        decide(member, id, "approve").andExpect(status().isForbidden());
        decide(otherManager, id, "approve").andExpect(status().isNotFound());
        actAs(otherManager);
        mvc.perform(get(URL + "/" + id)).andExpect(status().isNotFound());
        mvc.perform(get(URL)).andExpect(jsonPath("$.data.items", hasSize(0)));
        actAs(colleague);
        mvc.perform(get(URL + "/" + id)).andExpect(status().isNotFound());
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        actAs(manager);
        mvc.perform(get(URL).param("status", "PENDING").param("from", monday.toString())
                .param("departmentId", "" + department)).andExpect(jsonPath("$.data.items[*].id", contains((int) id)));
        mvc.perform(get(URL).param("from", monday.plusDays(1).toString()))
                .andExpect(jsonPath("$.data.items", hasSize(0)));
        decide(admin, id, "approve").andExpect(status().isOk());

        // Nobody decides on their own leave
        long own = applied(manager, casual, monday, monday);
        decide(manager, own, "approve").andExpect(status().isNotFound());
        decide(admin, own, "approve").andExpect(status().isOk());
    }

    @Test
    void approverSeesColleaguesAway() throws Exception {
        long other = applied(colleague, casual, monday, monday.plusDays(1));
        long id = applied(member, casual, monday.plusDays(1), monday.plusDays(2));
        actAs(manager);
        mvc.perform(get(URL + "/" + id)).andExpect(jsonPath("$.data.canDecide").value(true))
                .andExpect(jsonPath("$.data.colleaguesAway[*].user.id", contains(colleague.getId().intValue())));
        actAs(member);
        mvc.perform(get(URL + "/" + id)).andExpect(jsonPath("$.data.canDecide").value(false))
                .andExpect(jsonPath("$.data.colleaguesAway", hasSize(0)));

        String[] range = {monday.toString(), monday.plusDays(6).toString()};
        mvc.perform(get(URL + "/calendar").param("from", range[0]).param("to", range[1]))
                .andExpect(jsonPath("$.data", hasSize(0)));
        decide(manager, other, "approve").andExpect(status().isOk());
        actAs(member);
        mvc.perform(get(URL + "/calendar").param("from", range[0]).param("to", range[1]))
                .andExpect(jsonPath("$.data[*].user.id", contains(colleague.getId().intValue())))
                .andExpect(jsonPath("$.data[0].reason").doesNotExist());
        actAs(otherManager);
        mvc.perform(get(URL + "/calendar").param("from", range[0]).param("to", range[1]))
                .andExpect(jsonPath("$.data", hasSize(0)));
        mvc.perform(get(URL + "/calendar").param("from", "2026-01-01").param("to", "2026-12-31"))
                .andExpect(status().isBadRequest());
    }

    private ResultActions inbox(User user) throws Exception {
        actAs(user);
        return mvc.perform(get("/api/v1/notifications")).andExpect(status().isOk());
    }

    @Test
    void notificationsReachTheRightPeople() throws Exception {
        long id = applied(member, casual, monday, monday);
        inbox(manager).andExpect(jsonPath("$.data.items[0].type").value("LEAVE_REQUESTED"))
                .andExpect(jsonPath("$.data.items[0].leave.id").value(id))
                .andExpect(jsonPath("$.data.items[0].task").isEmpty());
        mvc.perform(get("/api/v1/notifications/unread-count")).andExpect(jsonPath("$.data.count").value(1));
        inbox(admin).andExpect(jsonPath("$.data.items", hasSize(0)));
        inbox(member).andExpect(jsonPath("$.data.items", hasSize(0)));
        decide(manager, id, "approve").andExpect(status().isOk());
        inbox(member).andExpect(jsonPath("$.data.items[*].type", contains("LEAVE_APPROVED")));

        // Without a manager who can decide, the administrators are told
        manager.setActive(false);
        users.saveAndFlush(manager);
        applied(member, casual, monday.plusDays(1), monday.plusDays(1));
        inbox(admin).andExpect(jsonPath("$.data.items[*].type", contains("LEAVE_REQUESTED")));
    }

    @Test
    void leaveOfTheHighestUserIsApprovedAutomatically() throws Exception {
        jdbc.update("update users set active = false where role_id in (select id from roles where level < 20)");
        apply(admin, casual, monday, monday, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.decidedBy").isEmpty());
    }

    @Test
    void startedLeaveIsCancelledByAnAdministrator() throws Exception {
        LocalDate workday = today;
        while (workday.getDayOfWeek().getValue() > 5) {
            workday = workday.minusDays(1);
        }
        long id = applied(member, sick, workday, workday);
        decide(manager, id, "approve").andExpect(status().isOk());
        actAs(member);
        mvc.perform(patch(URL + "/" + id + "/cancel")).andExpect(status().isConflict());
        actAs(admin);
        mvc.perform(patch(URL + "/" + id + "/cancel")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancelledBy.id").value(admin.getId()));
        inbox(member).andExpect(jsonPath("$.data.items[0].type").value("LEAVE_CANCELLED"));
    }

    @Test
    void attendanceCalendarKnowsLeaveHolidaysAndAbsence() throws Exception {
        // March 2026: the 2nd is a Monday
        employ(member, department, manager, LocalDate.of(2026, 3, 2));
        LeaveType type = types.findById(casual).orElseThrow();
        for (int day : new int[] {3, 4}) {
            HalfDay half = day == 4 ? HalfDay.SECOND_HALF : null;
            LocalDate date = LocalDate.of(2026, 3, day);
            jdbc.update("insert into leave_requests (user_id, leave_type_id, start_date, end_date, half_day, days, "
                    + "reason, status) values (?, ?, ?, ?, ?, 1, 'x', 'APPROVED')", member.getId(), type.getId(), date,
                    date, half == null ? null : half.name());
            for (HalfDay h : half == null ? HalfDay.values() : new HalfDay[] {half}) {
                jdbc.update("insert into leave_slots (request_id, user_id, leave_date, half) "
                        + "values ((select max(id) from leave_requests), ?, ?, ?)", member.getId(), date, h.name());
            }
        }
        for (int day : new int[] {2, 4}) {
            LocalDate date = LocalDate.of(2026, 3, day);
            Attendance recorded = new Attendance(member, date, date.atTime(9, 0).atZone(zone).toInstant());
            attendanceRules.calculate(recorded);
            attendance.saveAndFlush(recorded);
        }
        actAs(admin);
        send(post("/api/v1/holidays"), Map.of("date", "2026-03-05", "name", "Zq")).andExpect(status().isCreated());
        actAs(member);
        mvc.perform(get("/api/v1/attendance/calendar").param("month", "2026-03")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days", hasSize(31)))
                .andExpect(jsonPath("$.data.days[0].status").value("WEEKEND"))
                .andExpect(jsonPath("$.data.days[1].status").value("PRESENT"))
                .andExpect(jsonPath("$.data.days[2].status").value("LEAVE"))
                .andExpect(jsonPath("$.data.days[2].leave[0].leaveType").value("Casual Leave"))
                .andExpect(jsonPath("$.data.days[3].status").value("HALF_DAY"))
                .andExpect(jsonPath("$.data.days[3].otherHalf").value("LEAVE"))
                .andExpect(jsonPath("$.data.days[3].leave[0].halfDay").value("SECOND_HALF"))
                .andExpect(jsonPath("$.data.days[4].status").value("HOLIDAY"))
                .andExpect(jsonPath("$.data.days[5].status").value("ABSENT"))
                .andExpect(jsonPath("$.data.totals.PRESENT").value(1))
                .andExpect(jsonPath("$.data.totals.WEEKEND").value(9));
        mvc.perform(get("/api/v1/attendance/calendar").param("month", "2026-02"))
                .andExpect(jsonPath("$.data.days[1].status").isEmpty());
        mvc.perform(get("/api/v1/attendance/calendar").param("userId", colleague.getId().toString()))
                .andExpect(status().isForbidden());
        actAs(manager);
        mvc.perform(get("/api/v1/attendance/calendar").param("userId", member.getId().toString()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/attendance/calendar").param("userId", admin.getId().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void settingsNeedPermissionAndValidValues() throws Exception {
        actAs(manager);
        send(post("/api/v1/leave-types"), Map.of("name", "Zq", "paid", true)).andExpect(status().isForbidden());
        send(put("/api/v1/departments/" + department + "/leave-limits"), Map.of("limits", List.of()))
                .andExpect(status().isForbidden());
        send(post("/api/v1/holidays"), Map.of("date", monday, "name", "x")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/leave-types")).andExpect(status().isOk());
        actAs(admin);
        send(post("/api/v1/leave-types"), Map.of("name", "casual leave", "paid", true))
                .andExpect(status().isConflict());
        send(post("/api/v1/leave-types"), Map.of("name", "Zq", "paid", true, "daysPerYear", 1.2))
                .andExpect(status().isBadRequest());
        long id = created(send(post("/api/v1/leave-types"), Map.of("name", "Zq", "paid", true, "daysPerYear", 1)));
        send(put("/api/v1/leave-types/" + id), Map.of("name", "Zq", "paid", true, "active", false))
                .andExpect(status().isOk());
        apply(member, id, monday, monday, null).andExpect(status().isNotFound());
        actAs(admin);
        Map<String, Object> item = Map.of("leaveTypeId", casual, "allowed", true);
        send(put("/api/v1/departments/" + department + "/leave-limits"), Map.of("limits", List.of(item, item)))
                .andExpect(status().isBadRequest());
        send(post("/api/v1/holidays"), Map.of("date", "9999-01-01", "name", "x")).andExpect(status().isBadRequest());
    }

    @Test
    void leaveAcrossNewYearUsesBothYears() throws Exception {
        LocalDate from = LocalDate.of(today.getYear(), 12, 31);
        LocalDate to = LocalDate.of(today.getYear() + 1, 1, 8);
        actAs(member);
        send(post(URL + "/preview"), dates(casual, from.isAfter(today) ? from : today, to, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.balances[*].year", hasItem(today.getYear() + 1)));
    }
}
