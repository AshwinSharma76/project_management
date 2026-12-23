package com.example.project_management_backend.feature.attendance.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.entity.Shift;
import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.WorkMode;
import com.example.project_management_backend.feature.attendance.repository.AttendanceRepository;
import com.example.project_management_backend.feature.attendance.repository.ShiftRepository;
import com.example.project_management_backend.feature.attendance.service.AttendanceRules;
import com.example.project_management_backend.feature.leave.entity.Holiday;
import com.example.project_management_backend.feature.leave.repository.HolidayRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class ShiftAndCorrectionApiTest {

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

    @MockitoSpyBean AttendanceRules rules;
    @Autowired AttendanceRepository attendance;
    @Autowired ShiftRepository shifts;
    @Autowired HolidayRepository holidays;
    @Value("${app.time-zone}") ZoneId zone;

    private static final String CORRECTIONS = "/attendance/corrections";
    /** A Tuesday. */
    private static final LocalDate DAY = LocalDate.of(2026, 3, 10);

    User manager;
    User member;

    @BeforeEach
    void setUp() {
        manager = user("manager", roles.saveAndFlush(new Role("Test Sh High", null, 30)));
        member = user("member", roles.saveAndFlush(new Role("Test Sh Low", null, 40)));
        member.changeEmployment(null, manager, null);
        member.changeShift(shifts.saveAndFlush(
                new Shift("Zq Day", LocalTime.of(9, 0), LocalTime.of(18, 0), 10, 0)));
        users.saveAndFlush(member);
        actAs(member);
    }

    private Instant at(LocalDate date, String time) {
        return date.atTime(LocalTime.parse(time)).atZone(zone).toInstant();
    }

    /** @return late minutes and overtime minutes */
    private List<Integer> result(LocalDate date, String in, Instant out) {
        Attendance day = rules.newDay(member, date, at(date, in), WorkMode.OFFICE);
        day.checkOut(out);
        rules.calculate(day);
        return List.of(day.getLateMinutes(), day.getOvertimeMinutes());
    }

    @Test
    void countsLateMinutesAndOvertime() {
        assertThat(result(DAY, "08:50", at(DAY, "18:00"))).containsExactly(0, 0);
        assertThat(result(DAY, "09:10", at(DAY, "18:10"))).containsExactly(0, 0); // grace time
        assertThat(result(DAY, "09:11", at(DAY, "18:10"))).containsExactly(11, 0);
        assertThat(result(DAY, "09:00", at(DAY, "18:29"))).containsExactly(0, 0); // too short to count
        assertThat(result(DAY, "09:00", at(DAY, "19:30"))).containsExactly(0, 90);
        LocalDate sunday = LocalDate.of(2026, 3, 15);
        assertThat(result(sunday, "11:00", at(sunday, "13:00"))).containsExactly(0, 120);
        holidays.saveAndFlush(new Holiday(DAY, "Zq"));
        assertThat(result(DAY, "11:00", at(DAY, "13:00"))).containsExactly(0, 120);
    }

    @Test
    void aBreakAfterMidnightBelongsToTheDayBefore() {
        LocalDate next = DAY.plusDays(1);
        Attendance day = rules.newDay(member, DAY, at(DAY, "09:00"), WorkMode.OFFICE);
        day.checkOut(at(next, "00:10"));
        attendance.saveAndFlush(day);
        assertThat(rules.workDate(member, at(next, "00:40"))).isEqualTo(DAY);
        assertThat(rules.workDate(member, at(next, "04:20"))).isEqualTo(next);
        assertThat(rules.workDate(member, at(next, "08:55"))).isEqualTo(next);
    }

    @Test
    void theBreakOfTheShiftIsNeitherWorkNorMissing() {
        assertThat(overtime("18:00")).isZero(); // did not check out for lunch
        assertThat(overtime("18:00", "13:00", "14:00")).isZero();
        assertThat(overtime("19:00", "13:00", "14:00")).isEqualTo(60);
        assertThat(overtime("19:00", "13:00", "13:20")).isEqualTo(60);
        assertThat(overtime("19:30", "13:00", "14:00", "16:00", "16:30")).isEqualTo(60);
    }

    /** With a shift from 9 to 18 that has an hour of break. */
    private int overtime(String out, String... breaks) {
        member.getShift().update("Zq Day", LocalTime.of(9, 0), LocalTime.of(18, 0), 10, 60);
        Attendance day = rules.newDay(member, DAY, at(DAY, "09:00"), WorkMode.OFFICE);
        for (int i = 0; i < breaks.length; i += 2) {
            day.checkOut(at(DAY, breaks[i]));
            day.resume(at(DAY, breaks[i + 1]));
        }
        day.checkOut(at(DAY, out));
        rules.calculate(day);
        return day.getOvertimeMinutes();
    }

    @Test
    void approvedLeaveForTheMorningTakesTheLateMarkAway() throws Exception {
        LocalDate date = LocalDate.now(zone);
        while (date.getDayOfWeek().getValue() > 5) {
            date = date.minusDays(1);
        }
        Attendance day = rules.newDay(member, date, at(date, "13:30"), WorkMode.OFFICE);
        rules.calculate(day);
        attendance.saveAndFlush(day);
        assertThat(day.getLateMinutes()).isEqualTo(270);
        long type = created(sendAs(manager, "LEAVE_POLICY_MANAGE", "/leave-types", "name", "Zq", "paid", false,
                "backdateDays", 5));
        long leave = created(sendAs(member, "", "/leaves", "leaveTypeId", type, "startDate", date.toString(),
                "endDate", date.toString(), "halfDay", "FIRST_HALF", "reason", "x"));
        actAs(manager, "LEAVE_APPROVE", "LEAVE_POLICY_MANAGE");
        send("PATCH", "/leaves/" + leave + "/approve").andExpect(status().isOk());
        assertThat(late(date)).isZero();
        send("PATCH", "/leaves/" + leave + "/cancel").andExpect(status().isOk());
        assertThat(late(date)).isEqualTo(270);
    }

    @Test
    void aHolidayThatIsAddedLaterChangesTheDay() throws Exception {
        Attendance day = rules.newDay(member, DAY, at(DAY, "11:00"), WorkMode.OFFICE);
        day.checkOut(at(DAY, "13:00"));
        rules.calculate(day);
        attendance.saveAndFlush(day);
        assertThat(late(DAY)).isEqualTo(120);
        long holiday = created(sendAs(manager, "LEAVE_POLICY_MANAGE", "/holidays", "date", DAY.toString(),
                "name", "Zq"));
        assertThat(late(DAY)).isZero();
        send("DELETE", "/holidays/" + holiday).andExpect(status().isOk());
        assertThat(late(DAY)).isEqualTo(120);
    }

    private ResultActions sendAs(User user, String permission, String path, Object... body) throws Exception {
        actAs(user, permission);
        return send("POST", path, body);
    }

    private int late(LocalDate date) {
        return attendance.findByUserIdAndWorkDate(member.getId(), date).orElseThrow().getLateMinutes();
    }

    @Test
    void aCheckOutAfterTheRequestIsKept() throws Exception {
        LocalDate date = LocalDate.now(zone);
        Instant midnight = at(date, "00:00");
        Attendance day = attendance.saveAndFlush(
                rules.newDay(member, date, midnight.plusSeconds(1), WorkMode.OFFICE));
        long id = created(send("POST", CORRECTIONS, "date", date.toString(), "checkInAt", midnight.toString(),
                "reason", "x"));
        Instant out = midnight.plusSeconds(60);
        day.checkOut(out);
        attendance.saveAndFlush(day);
        actAs(manager, "ATTENDANCE_APPROVE");
        send("PATCH", CORRECTIONS + "/" + id + "/approve").andExpect(status().isOk());
        assertThat(attendance.findByUserIdAndWorkDate(member.getId(), date).orElseThrow().getCheckOutAt())
                .isEqualTo(out);
    }

    @Test
    void comingBackFromABreakAfterTheRequestIsKept() throws Exception {
        LocalDate date = LocalDate.now(zone);
        Instant midnight = at(date, "00:00");
        Attendance day = rules.newDay(member, date, midnight.plusSeconds(20), WorkMode.OFFICE);
        day.checkOut(midnight.plusSeconds(40));
        attendance.saveAndFlush(day);
        long id = created(send("POST", CORRECTIONS, "date", date.toString(), "checkInAt", midnight.toString(),
                "reason", "x"));
        Thread.sleep(20);
        Instant back = Instant.now();
        day.resume(back);
        attendance.saveAndFlush(day);
        actAs(manager, "ATTENDANCE_APPROVE");
        send("PATCH", CORRECTIONS + "/" + id + "/approve").andExpect(status().isOk());
        assertThat(day.getCheckInAt()).isEqualTo(midnight);
        assertThat(day.getCheckOutAt()).isNull();
        assertThat(day.getBreaks()).containsExactly(new WorkBreak(midnight.plusSeconds(40), back));
    }

    @Test
    void aForgottenBreakIsAddedByACorrection() throws Exception {
        LocalDate date = LocalDate.now(zone).minusDays(2);
        Attendance day = rules.newDay(member, date, at(date, "09:00"), WorkMode.OFFICE);
        day.checkOut(at(date, "18:00"));
        attendance.saveAndFlush(day);
        send("POST", CORRECTIONS, "date", date.toString(), "breaks", List.of(), "reason", "x")
                .andExpect(status().isBadRequest()); // nothing changes
        long id = created(send("POST", CORRECTIONS, "date", date.toString(), "breaks",
                List.of(Map.of("startAt", at(date, "13:00").toString(), "endAt", at(date, "13:45").toString())),
                "reason", "Lunch").andExpect(jsonPath("$.data.breaks.length()").value(1))
                .andExpect(jsonPath("$.data.oldBreakMinutes").value(0)));
        actAs(manager, "ATTENDANCE_APPROVE", "ATTENDANCE_VIEW");
        send("PATCH", CORRECTIONS + "/" + id + "/approve").andExpect(status().isOk());
        send("GET", "/attendance?from=" + date + "&userId=" + member.getId())
                .andExpect(jsonPath("$.data.items[0].breakMinutes").value(45))
                .andExpect(jsonPath("$.data.items[0].workedMinutes").value(495));
    }

    @Test
    void aNightShiftBelongsToTheDayItStarts() {
        member.changeShift(shifts.saveAndFlush(new Shift("Zq Night", LocalTime.of(22, 0), LocalTime.of(6, 0), 0, 0)));
        LocalDate next = DAY.plusDays(1);
        assertThat(rules.workDate(member, at(DAY, "21:50"))).isEqualTo(DAY);
        assertThat(rules.workDate(member, at(next, "00:30"))).isEqualTo(DAY);
        assertThat(rules.workDate(member, at(next, "06:30"))).isEqualTo(next);
        Attendance day = rules.newDay(member, DAY, at(next, "00:30"), WorkMode.OFFICE);
        rules.requireValidTimes(day, at(next, "00:30"), at(next, "06:00"));
        rules.calculate(day);
        assertThat(day.getLateMinutes()).isEqualTo(150);
        attendance.saveAndFlush(day);
        assertThat(rules.workDate(member, at(next, "05:00"))).isEqualTo(DAY); // back from a break
        day.checkOut(at(next, "05:30"));
        attendance.saveAndFlush(day);
        assertThat(rules.workDate(member, at(next, "06:30"))).isEqualTo(DAY);
        assertThat(rules.workDate(member, at(next, "10:00"))).isEqualTo(next);
    }

    @Test
    void aShiftAtMidnightCanStartTheEveningBefore() {
        member.changeShift(shifts.saveAndFlush(new Shift("Zq Midnight", LocalTime.of(0, 0), LocalTime.of(8, 0), 0, 0)));
        LocalDate next = DAY.plusDays(1);
        assertThat(rules.workDate(member, at(DAY, "07:00"))).isEqualTo(DAY);
        assertThat(rules.workDate(member, at(DAY, "19:00"))).isEqualTo(DAY);
        assertThat(rules.workDate(member, at(DAY, "23:50"))).isEqualTo(next);
        Attendance day = rules.newDay(member, next, at(DAY, "23:50"), WorkMode.OFFICE);
        rules.requireValidTimes(day, at(DAY, "23:50"), at(next, "08:00"));
        rules.calculate(day);
        assertThat(day.getLateMinutes()).isZero();
    }

    @Test
    void beforeAShiftAtMidnightTodayIsAlreadyTheNextDay() throws Exception {
        LocalDate date = LocalDate.now(zone);
        Attendance finished = rules.newDay(member, date, Instant.now().minusSeconds(60), WorkMode.OFFICE);
        finished.checkOut(Instant.now());
        attendance.saveAndFlush(finished);
        send("GET", "/attendance/today").andExpect(jsonPath("$.data.date").value(date.toString()));

        doReturn(date.plusDays(1)).when(rules).workDate(any(), any());
        send("GET", "/attendance/today").andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        send("POST", "/attendance/check-in").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.date").value(date.plusDays(1).toString()));
    }

    @Test
    void checksInFromHome() throws Exception {
        send("POST", "/attendance/check-in", "workMode", "HOME").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.workMode").value("HOME"))
                .andExpect(jsonPath("$.data.shift.name").value("Zq Day"));
        send("GET", "/attendance/my").andExpect(jsonPath("$.data.daysFromHome").value(1));
        actAs(manager, "ATTENDANCE_VIEW");
        String url = "/attendance?userId=" + member.getId() + "&workMode=";
        send("GET", url + "HOME").andExpect(jsonPath("$.data.totalItems").value(1));
        send("GET", url + "OFFICE").andExpect(jsonPath("$.data.totalItems").value(0));
    }

    @Test
    void managesShifts() throws Exception {
        send("POST", "/shifts", "name", "x", "startTime", "09:00", "endTime", "10:00", "graceMinutes", 0)
                .andExpect(status().isForbidden());
        actAs(manager, "ATTENDANCE_MANAGE");
        long id = created(send("POST", "/shifts", "name", "Zq Late", "startTime", "14:00", "endTime", "23:00",
                "graceMinutes", 5));
        send("POST", "/shifts", "name", "zq late", "startTime", "14:00", "endTime", "23:00", "graceMinutes", 5)
                .andExpect(status().isConflict());
        send("PUT", "/shifts/" + id, "name", "Zq Late", "startTime", "14:00", "endTime", "14:00", "graceMinutes", 5)
                .andExpect(status().isBadRequest());
        send("PUT", "/shifts/" + id, "name", "Zq Late", "startTime", "14:00", "endTime", "23:00", "graceMinutes", 5,
                "breakMinutes", 45).andExpect(jsonPath("$.data.breakMinutes").value(45));
        send("PUT", "/shifts/" + id, "name", "Zq Late", "startTime", "14:00", "endTime", "23:00", "graceMinutes", 5)
                .andExpect(jsonPath("$.data.breakMinutes").value(45));
        send("PUT", "/shifts/" + id, "name", "Zq Late", "startTime", "14:00", "endTime", "14:30", "graceMinutes", 5)
                .andExpect(status().isBadRequest());
        send("PATCH", "/shifts/" + id + "/default").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultShift").value(true));
        assertThat(shifts.findAll().stream().filter(Shift::isDefaultShift)).hasSize(1);
        send("PATCH", "/shifts/" + id + "/status", "active", false).andExpect(status().isConflict());
        send("PATCH", "/shifts/" + member.getShift().getId() + "/status", "active", false)
                .andExpect(status().isConflict());
        send("GET", "/shifts?search=zq").andExpect(jsonPath("$.data.items[*].name", contains("Zq Day", "Zq Late")));
    }

    @Test
    void theManagerApprovesACorrection() throws Exception {
        LocalDate date = LocalDate.now(zone).minusDays(2);
        attendance.saveAndFlush(rules.newDay(member, date, at(date, "11:00"), WorkMode.OFFICE));
        send("POST", CORRECTIONS, "date", date.toString(), "checkInAt", at(date, "09:00").toString(), "reason", "x")
                .andExpect(status().isBadRequest()); // the check-out is missing as well
        long id = created(send("POST", CORRECTIONS, "date", date.toString(), "checkInAt",
                at(date, "09:00").toString(), "checkOutAt", at(date, "18:00").toString(), "reason", "Forgot")
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.oldCheckInAt").isNotEmpty()));
        send("POST", CORRECTIONS, "date", date.toString(), "checkOutAt", at(date, "19:00").toString(), "reason", "x")
                .andExpect(status().isConflict());
        actAs(member, "ATTENDANCE_APPROVE", "ATTENDANCE_MANAGE");
        send("PATCH", CORRECTIONS + "/" + id + "/approve").andExpect(status().isForbidden());

        actAs(manager, "ATTENDANCE_APPROVE");
        send("GET", CORRECTIONS + "?status=PENDING").andExpect(jsonPath("$.data.totalItems").value(1));
        send("PATCH", CORRECTIONS + "/" + id + "/approve", "note", "ok").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.decidedBy.id").value(manager.getId()));
        send("PATCH", CORRECTIONS + "/" + id + "/reject").andExpect(status().isConflict());

        actAs(member);
        Attendance day = attendance.findByUserIdAndWorkDate(member.getId(), date).orElseThrow();
        assertThat(day.getCheckInAt()).isEqualTo(at(date, "09:00"));
        assertThat(day.getLateMinutes()).isZero();
        assertThat(day.getCorrectedBy().getId()).isEqualTo(manager.getId());
        send("GET", "/notifications").andExpect(jsonPath("$.data.items[0].type").value("CORRECTION_APPROVED"))
                .andExpect(jsonPath("$.data.items[0].correction.date").value(date.toString()));
    }

    @Test
    void aMissedDayIsAddedAndWrongRequestsAreRefused() throws Exception {
        LocalDate date = LocalDate.now(zone).minusDays(3);
        String in = at(date, "09:00").toString();
        String out = at(date, "18:00").toString();
        send("POST", CORRECTIONS, "date", date.toString(), "checkOutAt", out, "reason", "x")
                .andExpect(status().isBadRequest());
        send("POST", CORRECTIONS, "date", date.toString(), "checkInAt", out, "checkOutAt", in, "reason", "x")
                .andExpect(status().isBadRequest());
        send("POST", CORRECTIONS, "date", date.minusDays(40).toString(), "checkInAt", in, "checkOutAt", out,
                "reason", "x").andExpect(status().isBadRequest());
        long cancelled = created(send("POST", CORRECTIONS, "date", date.toString(), "checkInAt", in,
                "checkOutAt", out, "reason", "x"));
        send("PATCH", CORRECTIONS + "/" + cancelled + "/cancel").andExpect(status().isOk());
        long id = created(send("POST", CORRECTIONS, "date", date.toString(), "checkInAt", in, "checkOutAt", out,
                "workMode", "HOME", "reason", "x"));

        User other = user("other", manager.getRole());
        actAs(other, "ATTENDANCE_APPROVE");
        send("PATCH", CORRECTIONS + "/" + id + "/approve").andExpect(status().isForbidden());
        send("GET", CORRECTIONS).andExpect(jsonPath("$.data.totalItems").value(0));
        actAs(other, "ATTENDANCE_APPROVE", "ATTENDANCE_MANAGE");
        send("PATCH", CORRECTIONS + "/" + id + "/approve").andExpect(status().isOk());
        Attendance day = attendance.findByUserIdAndWorkDate(member.getId(), date).orElseThrow();
        assertThat(day.getWorkMode()).isEqualTo(WorkMode.HOME);
        assertThat(day.getCheckOutAt()).isEqualTo(at(date, "18:00"));
    }
}
