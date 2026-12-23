package com.example.project_management_backend.feature.attendance.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.repository.AttendanceRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.Duration;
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
class AttendanceApiTest {

    private static final String URL = "/api/v1/attendance";
    private static final Set<String> NONE = Set.of();
    private static final Set<String> VIEW = Set.of("ATTENDANCE_VIEW");
    private static final Set<String> MANAGE = Set.of("ATTENDANCE_VIEW", "ATTENDANCE_MANAGE");

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired AttendanceRepository attendance;
    @Value("${app.time-zone}") ZoneId zone;
    @MockitoBean CurrentActorProvider actorProvider;

    User manager;
    User member;
    User colleague;
    LocalDate past;

    @BeforeEach
    void setUp() {
        manager = user("manager", roles.saveAndFlush(new Role("Test At Manager", null, 3)));
        Role memberRole = roles.saveAndFlush(new Role("Test At Member", null, 4));
        member = user("a member", memberRole);
        colleague = user("b colleague", memberRole);
        past = LocalDate.of(2026, 3, 10);
        actAs(member, NONE);
    }

    private User user(String name, Role role) {
        String login = "zq." + name.replace(" ", "");
        return users.saveAndFlush(new User("Zq " + name, login, login + "@example.com", "x", role));
    }

    private void actAs(User user, Set<String> permissions) {
        when(actorProvider.current()).thenReturn(new Actor(user.getId(), user.getRole().getLevel(), permissions));
    }

    private Instant at(LocalDate date, String time) {
        return date.atTime(java.time.LocalTime.parse(time)).atZone(zone).toInstant();
    }

    private Attendance day(User user, LocalDate date, String in, String out) {
        Attendance day = new Attendance(user, date, at(date, in));
        if (out != null) {
            day.checkOut(at(date, out));
        }
        return attendance.saveAndFlush(day);
    }

    private ResultActions correct(Attendance day, Instant in, Instant out) throws Exception {
        String body = "{" + (in == null ? "" : "\"checkInAt\":\"" + in + "\"") + (in != null && out != null ? "," : "")
                + (out == null ? "" : "\"checkOutAt\":\"" + out + "\"") + "}";
        return mvc.perform(patch(URL + "/" + day.getId()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void oneCheckInAndOneCheckOutPerDay() throws Exception {
        mvc.perform(get(URL + "/today")).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(post(URL + "/check-out")).andExpect(status().isConflict());
        mvc.perform(post(URL + "/check-in")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.date").value(LocalDate.now(zone).toString()))
                .andExpect(jsonPath("$.data.user.id").value(member.getId()))
                .andExpect(jsonPath("$.data.workedMinutes").isEmpty());
        mvc.perform(post(URL + "/check-in")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You have already checked in today"));
        mvc.perform(post(URL + "/check-out")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workedMinutes").value(0));
        mvc.perform(post(URL + "/check-out")).andExpect(status().isConflict());
        mvc.perform(post(URL + "/check-in")).andExpect(status().isConflict());
        mvc.perform(get(URL + "/today")).andExpect(jsonPath("$.data.checkOutAt").isNotEmpty());
    }

    @Test
    void nightShiftEndsOnTheDayItStarted() throws Exception {
        LocalDate yesterday = LocalDate.now(zone).minusDays(1);
        attendance.saveAndFlush(new Attendance(member, yesterday, Instant.now().minus(Duration.ofHours(8))));
        mvc.perform(get(URL + "/today")).andExpect(jsonPath("$.data.date").value(yesterday.toString()));
        mvc.perform(post(URL + "/check-in")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Check out of your last shift first"));
        mvc.perform(post(URL + "/check-out")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.date").value(yesterday.toString()))
                .andExpect(jsonPath("$.data.workedMinutes").value(480));
        mvc.perform(post(URL + "/check-in")).andExpect(status().isCreated());
    }

    @Test
    void forgottenCheckOutDoesNotBlockTheNextDay() throws Exception {
        attendance.saveAndFlush(new Attendance(member, LocalDate.now(zone).minusDays(1),
                Instant.now().minus(Duration.ofHours(17))));
        mvc.perform(post(URL + "/check-out")).andExpect(status().isConflict());
        mvc.perform(post(URL + "/check-in")).andExpect(status().isCreated());
    }

    @Test
    void myMonthAddsUpOnlyMyDays() throws Exception {
        day(member, LocalDate.of(2026, 3, 31), "09:00", "17:30");
        day(member, LocalDate.of(2026, 3, 1), "09:00", "10:00");
        day(member, past, "09:00", null);
        day(member, LocalDate.of(2026, 4, 1), "09:00", "17:00");
        day(colleague, past, "09:00", "17:00");
        mvc.perform(get(URL + "/my").param("month", "2026-03")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.month").value("2026-03"))
                .andExpect(jsonPath("$.data.daysPresent").value(3))
                .andExpect(jsonPath("$.data.workedMinutes").value(570))
                .andExpect(jsonPath("$.data.days[*].date", contains("2026-03-01", "2026-03-10", "2026-03-31")));
        mvc.perform(get(URL + "/my")).andExpect(jsonPath("$.data.month")
                .value(java.time.YearMonth.now(zone).toString()));
        mvc.perform(get(URL + "/my").param("month", "march")).andExpect(status().isBadRequest());
    }

    @Test
    void listShowsOnlyLowerLevelsAndFilters() throws Exception {
        day(member, past, "09:00", "17:00");
        day(colleague, past, "10:00", null);
        day(member, past.minusDays(1), "09:00", "17:00");
        day(manager, past, "09:00", "17:00");
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        actAs(manager, VIEW);
        mvc.perform(get(URL).param("from", "2026-03-01").param("to", "2026-03-31")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].user.fullName",
                        contains("Zq a member", "Zq b colleague", "Zq a member")));
        mvc.perform(get(URL).param("to", "2026-03-10")).andExpect(jsonPath("$.data.items", hasSize(2)));
        mvc.perform(get(URL).param("from", "2026-03-01").param("to", "2026-03-31")
                .param("userId", colleague.getId().toString())).andExpect(jsonPath("$.data.items", hasSize(1)));
        mvc.perform(get(URL).param("from", "2026-03-02").param("to", "2026-03-01"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(URL).param("size", "500")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.size").isNotEmpty());
        mvc.perform(get(URL).param("from", "yesterday")).andExpect(status().isBadRequest());
    }

    @Test
    void correctionSetsTimesAndNamesWhoDidIt() throws Exception {
        Attendance day = day(member, past, "09:00", null);
        actAs(manager, MANAGE);
        correct(day, null, at(past, "18:15")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workedMinutes").value(555))
                .andExpect(jsonPath("$.data.correctedBy.id").value(manager.getId()));
        correct(day, at(past, "08:45"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workedMinutes").value(570));
    }

    @Test
    void correctionRefusesImpossibleTimes() throws Exception {
        Attendance day = day(member, past, "09:00", "17:00");
        actAs(manager, MANAGE);
        correct(day, null, null).andExpect(status().isBadRequest());
        correct(day, null, at(past, "09:00")).andExpect(status().isBadRequest());
        correct(day, null, at(past.plusDays(1), "09:01")).andExpect(status().isBadRequest());
        correct(day, at(past.minusDays(1), "23:59"), null).andExpect(status().isBadRequest());
        correct(day, Instant.MIN, null).andExpect(status().isBadRequest());
        correct(day, null, Instant.MIN).andExpect(status().isBadRequest());
        correct(day, null, Instant.MAX).andExpect(status().isBadRequest());
        correct(day, at(past, "00:00"), null).andExpect(status().isOk());
        correct(day, null, Instant.now().plusSeconds(60)).andExpect(status().isBadRequest());
        mvc.perform(patch(URL + "/" + day.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"checkInAt\":\"9 o'clock\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void correctionNeedsPermissionAndAuthority() throws Exception {
        Attendance own = day(manager, past, "09:00", "17:00");
        Attendance other = day(member, past, "09:00", "17:00");
        actAs(manager, VIEW);
        correct(other, null, at(past, "18:00")).andExpect(status().isForbidden());
        actAs(manager, MANAGE);
        correct(own, null, at(past, "18:00")).andExpect(status().isForbidden());
        mvc.perform(patch(URL + "/-1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }
}
