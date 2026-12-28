package com.example.project_management_backend.feature.attendance.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.attendance.entity.Attendance;
import com.example.project_management_backend.feature.attendance.entity.Shift;
import com.example.project_management_backend.feature.attendance.entity.WorkBreak;
import com.example.project_management_backend.feature.attendance.enums.DayStatus;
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
import jakarta.persistence.EntityManager;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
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
class AttendanceSheetApiTest {

    private static final String URL = "/api/v1/attendance";
    /** The 1st is a Sunday, the 2nd a Monday. */
    private static final YearMonth MONTH = YearMonth.of(2026, 3);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired ShiftRepository shifts;
    @Autowired HolidayRepository holidays;
    @Autowired AttendanceRepository attendance;
    @Autowired AttendanceRules rules;
    @Autowired EntityManager entityManager;
    @Autowired JdbcTemplate jdbc;
    @Value("${app.time-zone}") ZoneId zone;
    @MockitoBean CurrentActorProvider actorProvider;

    User manager;
    User member;
    User colleague;

    @BeforeEach
    void setUp() {
        manager = user("manager", roles.saveAndFlush(new Role("Test Sheet High", null, 30)));
        Role low = roles.saveAndFlush(new Role("Test Sheet Low", null, 40));
        member = user("a member", low);
        colleague = user("b colleague", low);
        Shift shift = shifts.saveAndFlush(new Shift("Zq Day", LocalTime.of(9, 30), LocalTime.of(18, 30), 15, 0));
        member.changeShift(shift);
        users.saveAndFlush(member);
        actAs(manager, "ATTENDANCE_MANAGE", "ATTENDANCE_VIEW");
    }

    private User user(String name, Role role) {
        String login = "zq." + name.replace(" ", "");
        return users.saveAndFlush(new User("Zq " + name, login, login + "@example.com", "x", role));
    }

    private void actAs(User user, String... permissions) {
        when(actorProvider.current())
                .thenReturn(new Actor(user.getId(), user.getRole().getLevel(), Set.of(permissions)));
    }

    private Instant at(int day, String time) {
        return MONTH.atDay(day).atTime(LocalTime.parse(time)).atZone(zone).toInstant();
    }

    private Attendance day(int day) {
        entityManager.flush();
        entityManager.clear();
        return attendance.findByUserIdAndWorkDate(member.getId(), MONTH.atDay(day)).orElse(null);
    }

    private byte[] template(YearMonth month) throws Exception {
        MockHttpServletResponse file = mvc.perform(get(URL + "/template").param("month", month.toString()))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(file.getHeader("Content-Disposition")).contains("attendance-" + month + ".xlsx");
        return file.getContentAsByteArray();
    }

    private interface Change {
        void to(XSSFSheet sheet);
    }

    private static byte[] edit(byte[] file, Change change) throws Exception {
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(file));
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            change.to(book.getSheet("Attendance"));
            book.write(out);
            return out.toByteArray();
        }
    }

    /** @param line 0 for the status, 1 for the check-in, 2 for the check-out */
    private static Cell cell(XSSFSheet sheet, User user, int line, int day) {
        for (Row row : sheet) {
            if (row.getRowNum() > 1 && row.getCell(0).getNumericCellValue() == user.getId()) {
                return sheet.getRow(row.getRowNum() + line).getCell(2 + day);
            }
        }
        throw new AssertionError("not in the sheet: " + user.getId());
    }

    /** Status, check-in and check-out as somebody types them; null leaves the cell alone. */
    private void fill(XSSFSheet sheet, User user, int day, String... values) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] != null) {
                cell(sheet, user, i, day).setCellValue(values[i]);
            }
        }
    }

    private ResultActions upload(byte[] file) throws Exception {
        entityManager.flush();
        entityManager.clear();
        return mvc.perform(multipart(URL + "/upload").file(new MockMultipartFile("file", "a.xlsx", null, file)));
    }

    private ResultActions upload(Change change) throws Exception {
        return upload(edit(template(MONTH), change));
    }

    private ResultActions refused(Change change) throws Exception {
        return upload(change).andExpect(status().isBadRequest());
    }

    /** @param fields names and values, one after the other */
    private ResultActions write(int day, Object... fields) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("userId", member.getId(), "date", MONTH.atDay(day)));
        for (int i = 0; i < fields.length; i += 2) {
            body.put((String) fields[i], fields[i + 1]);
        }
        return mvc.perform(put(URL + "/days").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    @Test
    void theTemplateShowsWhatIsKnown() throws Exception {
        holidays.saveAndFlush(new Holiday(MONTH.atDay(3), "Zq"));
        Attendance recorded = rules.newDay(member, MONTH.atDay(4), at(4, "09:30").plusSeconds(42), WorkMode.HOME);
        recorded.correct(recorded.getCheckInAt(), at(4, "18:45"), List.of(), null);
        rules.calculate(recorded);
        attendance.saveAndFlush(recorded);
        jdbc.update("insert into leave_types (name, paid) values ('Zq Sheet', true)");
        jdbc.update("insert into leave_requests (user_id, leave_type_id, start_date, end_date, days, reason, status) "
                + "values (?, (select id from leave_types where name = 'Zq Sheet'), '2026-03-05', '2026-03-05', 1, "
                + "'x', 'APPROVED')", member.getId());
        jdbc.update("insert into leave_slots (request_id, user_id, leave_date, half) select max(id), ?, "
                + "date '2026-03-05', h from leave_requests, (values ('FIRST_HALF'), ('SECOND_HALF')) v(h) group by h",
                member.getId());
        byte[] file = template(MONTH);
        edit(file, sheet -> {
            assertThat(cell(sheet, member, 0, 1).getStringCellValue()).isEqualTo("H");
            assertThat(cell(sheet, member, 0, 2).toString()).isEmpty();
            assertThat(cell(sheet, member, 0, 3).getStringCellValue()).isEqualTo("H");
            assertThat(cell(sheet, member, 0, 4).getStringCellValue()).isEqualTo("WFH");
            assertThat(cell(sheet, member, 1, 4).getLocalDateTimeCellValue().toLocalTime()).isEqualTo("09:30");
            assertThat(cell(sheet, member, 0, 5).getStringCellValue()).isEqualTo("L");
            assertThat(sheet.getProtect()).isTrue();
            assertThat(cell(sheet, member, 0, 2).getCellStyle().getLocked()).isFalse();
            assertThat(sheet.getRow(2).getCell(0).getCellStyle().getLocked()).isTrue();
            assertThat(sheet.getRow(2).getCell(1).getCellStyle().getLocked()).isTrue();
            assertThat(sheet.getDataValidations()).hasSize(2);
        });
        upload(file).andExpect(status().isOk()).andExpect(jsonPath("$.data.usersInSheet").value(2))
                .andExpect(jsonPath("$.data.daysChanged").value(0));
        assertThat(day(4).getCheckInAt()).isEqualTo(at(4, "09:30").plusSeconds(42));
        assertThat(day(1)).isNull();
    }

    @Test
    void savesAWholeMonth() throws Exception {
        Change month = sheet -> {
            fill(sheet, member, 2, "P", "09:30", "18:30");
            fill(sheet, member, 3, "wfh ", "9:50", "8:00 PM");
            fill(sheet, member, 4, "HD", "14:00", "18:30");
            fill(sheet, member, 5, "P", "09:30", "13:30");
            fill(sheet, member, 6, "WFH", "09:30", "16:29");
            fill(sheet, member, 7, "P", "10:00", "12:00"); // a Saturday
            fill(sheet, member, 9, "HD-WFH");
            fill(sheet, member, 10, "A");
            fill(sheet, member, 11, "L");
            fill(sheet, member, 12, "H");
            fill(sheet, member, 13, "P");
            cell(sheet, member, 0, 16).setCellValue("P");
            cell(sheet, member, 1, 16).setCellValue(9.5 / 24);
            cell(sheet, member, 2, 16).setCellValue(16.5 / 24);
            fill(sheet, colleague, 2, "A");
        };
        upload(month).andExpect(status().isOk()).andExpect(jsonPath("$.data.month").value("2026-03"))
                .andExpect(jsonPath("$.data.usersChanged").value(2))
                .andExpect(jsonPath("$.data.daysChanged").value(13));
        Attendance first = day(2);
        assertThat(first.getStatus()).isEqualTo(DayStatus.PRESENT);
        assertThat(first.getCheckInAt()).isEqualTo(at(2, "09:30"));
        assertThat(first.getCheckOutAt()).isEqualTo(at(2, "18:30"));
        assertThat(first.getShiftName()).isEqualTo("Zq Day");
        assertThat(first.getCorrectedBy().getId()).isEqualTo(manager.getId());
        assertThat(day(3).getWorkMode()).isEqualTo(WorkMode.HOME);
        assertThat(day(3).getLateMinutes()).isEqualTo(20);
        assertThat(day(3).getOvertimeMinutes()).isEqualTo(70);
        assertThat(day(4).getMark()).isEqualTo(DayStatus.HALF_DAY);
        assertThat(day(4).getLateMinutes()).isZero(); // came for the second half
        assertThat(day(5).getStatus()).isEqualTo(DayStatus.HALF_DAY);
        assertThat(day(5).getMark()).isNull();
        assertThat(day(6).getStatus()).isEqualTo(DayStatus.HALF_DAY);
        assertThat(day(6).getOvertimeMinutes()).isZero();
        assertThat(day(7).getStatus()).isEqualTo(DayStatus.PRESENT);
        assertThat(day(7).getOvertimeMinutes()).isEqualTo(120);
        assertThat(day(9).getStatus()).isEqualTo(DayStatus.HALF_DAY);
        assertThat(day(13).getCheckInAt()).isNull();
        assertThat(day(16).getStatus()).isEqualTo(DayStatus.PRESENT); // exactly at the limit

        String user = member.getId().toString();
        mvc.perform(get(URL + "/calendar").param("month", "2026-03").param("userId", user))
                .andExpect(jsonPath("$.data.days[4].otherHalf").value("ABSENT"))
                .andExpect(jsonPath("$.data.days[8].workMode").value("HOME"))
                .andExpect(jsonPath("$.data.days[9].status").value("ABSENT"))
                .andExpect(jsonPath("$.data.days[10].status").value("LEAVE"))
                .andExpect(jsonPath("$.data.days[11].status").value("HOLIDAY"))
                .andExpect(jsonPath("$.data.days[12].status").value("PRESENT"));
        mvc.perform(get(URL).param("from", "2026-03-01").param("to", "2026-03-31").param("userId", user)
                .param("status", "HALF_DAY")).andExpect(jsonPath("$.data.totalItems").value(4));
        mvc.perform(get(URL).param("from", "2026-03-01").param("to", "2026-03-31").param("userId", user)
                .param("workMode", "OFFICE").param("sort", "checkInAt")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(6));
        actAs(member);
        mvc.perform(get(URL + "/my").param("month", "2026-03"))
                .andExpect(jsonPath("$.data.daysPresent").value(9))
                .andExpect(jsonPath("$.data.halfDays").value(4))
                .andExpect(jsonPath("$.data.daysFromHome").value(3));

        actAs(manager, "ATTENDANCE_MANAGE");
        upload(month).andExpect(jsonPath("$.data.daysChanged").value(0));
        upload(sheet -> fill(sheet, member, 5, null, null, "18:30")).andExpect(status().isOk());
        assertThat(day(5).getStatus()).isEqualTo(DayStatus.PRESENT); // half a day only because of the times
        upload(sheet -> fill(sheet, member, 4, null, "13:45", null)).andExpect(status().isOk());
        assertThat(day(4).getStatus()).isEqualTo(DayStatus.HALF_DAY); // written by hand
    }

    @Test
    void anAbsenceHidesTheTimesButKeepsThem() throws Exception {
        write(2, "status", "PRESENT", "checkInAt", at(2, "09:30"), "checkOutAt", at(2, "18:30"),
                "breaks", List.of(new WorkBreak(at(2, "13:00"), at(2, "14:00")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.breakMinutes").value(60));
        refused(sheet -> fill(sheet, member, 2, "A"))
                .andExpect(jsonPath("$.errors", aMapWithSize(1)));
        upload(sheet -> {
            fill(sheet, member, 2, "A");
            cell(sheet, member, 1, 2).setBlank();
            cell(sheet, member, 2, 2).setBlank();
        }).andExpect(status().isOk());
        assertThat(day(2).getStatus()).isEqualTo(DayStatus.ABSENT);
        assertThat(day(2).getCheckInAt()).isEqualTo(at(2, "09:30"));
        mvc.perform(get(URL).param("from", "2026-03-02").param("to", "2026-03-02")
                .param("userId", member.getId().toString()))
                .andExpect(jsonPath("$.data.items[0].status").value("ABSENT"))
                .andExpect(jsonPath("$.data.items[0].checkInAt").isEmpty())
                .andExpect(jsonPath("$.data.items[0].workMode").isEmpty());
        upload(sheet -> fill(sheet, member, 2, "P")).andExpect(status().isOk());
        assertThat(day(2).getStatus()).isEqualTo(DayStatus.PRESENT);
        assertThat(day(2).breakTime()).hasMinutes(60);
    }

    @Test
    void oneMistakeStopsEverythingAndEveryMistakeIsNamed() throws Exception {
        refused(sheet -> {
            fill(sheet, member, 2, "P", "09:30", "18:30");
            fill(sheet, member, 3, "X");
            fill(sheet, member, 4, "P", "half past nine");
            fill(sheet, member, 5, "A", "09:30");
            fill(sheet, member, 6, null, "09:30");
            fill(sheet, member, 9, "P", null, "18:30");
            fill(sheet, member, 10, "P", "09:30", "06:30");
            cell(sheet, member, 0, 11).setCellValue("P");
            cell(sheet, member, 1, 11).setCellValue(930);
        }).andExpect(jsonPath("$.message").value("The sheet has 7 mistakes. Nothing was saved."))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.F3").value(containsString("HD-WFH")))
                .andExpect(jsonPath("$.errors.G4").value(containsString("time such as")))
                .andExpect(jsonPath("$.errors.H3").value(containsString("no times")))
                .andExpect(jsonPath("$.errors.I3").value(containsString("Write a status")))
                .andExpect(jsonPath("$.errors.L5").value(containsString("needs a check-in")))
                .andExpect(jsonPath("$.errors.M5").value(containsString("16 hours")))
                .andExpect(jsonPath("$.errors.N4").isNotEmpty());
        assertThat(day(2)).isNull();
    }

    @Test
    void userIdAndNameCannotBeChanged() throws Exception {
        Consumer<XSSFSheet> valid = sheet -> fill(sheet, member, 2, "P");
        refused(sheet -> {
            valid.accept(sheet);
            for (int row = 2; row < 5; row++) {
                sheet.getRow(row).getCell(1).setCellValue("Zq other");
            }
        }).andExpect(jsonPath("$.errors.B3").value(containsString("cannot be changed")));
        refused(sheet -> sheet.getRow(3).getCell(1).setCellValue("Zq other"))
                .andExpect(jsonPath("$.errors.B4").exists());
        refused(sheet -> sheet.getRow(3).getCell(0).setCellValue(colleague.getId()))
                .andExpect(jsonPath("$.errors").isNotEmpty());
        refused(sheet -> sheet.getRow(3).getCell(0).setBlank())
                .andExpect(jsonPath("$.errors.A4").exists());
        for (long id : new long[] {manager.getId(), -5}) { // the own level, and nobody
            refused(sheet -> {
                for (int row = 2; row < 5; row++) {
                    sheet.getRow(row).getCell(0).setCellValue(id);
                }
            }).andExpect(jsonPath("$.errors.B3").value(containsString("not found")));
        }
        refused(sheet -> sheet.getRow(1).getCell(4).setCellValue("02 Feb Mon"))
                .andExpect(jsonPath("$.message").value(containsString("Download a new one")));
        refused(sheet -> sheet.getRow(0).getCell(1).setCellValue("2026-02")); // starts on a Sunday as well
        upload("not a file".getBytes()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("not an Excel file")));
        upload(new byte[0]).andExpect(status().isBadRequest());
        mvc.perform(multipart(URL + "/upload")).andExpect(status().isBadRequest());
        assertThat(day(2)).isNull();
    }

    @Test
    void theFutureOnlyKnowsLeaveAndHolidays() throws Exception {
        YearMonth next = YearMonth.now(zone).plusMonths(1);
        int workday = next.atDay(1).datesUntil(next.atEndOfMonth())
                .filter(d -> d.getDayOfWeek().getValue() < 6).findFirst().orElseThrow().getDayOfMonth();
        for (String wrong : List.of("P", "A", "HD")) {
            upload(edit(template(next), sheet -> fill(sheet, member, workday, wrong)))
                    .andExpect(status().isBadRequest());
        }
        upload(edit(template(next), sheet -> fill(sheet, member, workday, "L"))).andExpect(status().isOk());
        entityManager.clear();
        assertThat(attendance.findByUserIdAndWorkDate(member.getId(), next.atDay(workday)).orElseThrow().getStatus())
                .isEqualTo(DayStatus.LEAVE);
        mvc.perform(get(URL + "/template").param("month", "2099-01")).andExpect(status().isBadRequest());
    }

    @Test
    void daysBeforeJoiningStayEmpty() throws Exception {
        member.changeEmployment(null, null, MONTH.atDay(10));
        users.saveAndFlush(member);
        refused(sheet -> {
            assertThat(cell(sheet, member, 0, 1).toString()).isEmpty();
            fill(sheet, member, 9, "P");
        }).andExpect(jsonPath("$.errors.L3").value(containsString("joining")));
        upload(sheet -> fill(sheet, member, 10, "P")).andExpect(status().isOk());
        write(9, "status", "PRESENT").andExpect(status().isBadRequest());
    }

    @Test
    void aNightShiftGoesOnAfterMidnight() throws Exception {
        member.changeShift(shifts.saveAndFlush(
                new Shift("Zq Night", LocalTime.of(22, 0), LocalTime.of(6, 0), 0, 0)));
        users.saveAndFlush(member);
        upload(sheet -> {
            fill(sheet, member, 2, "P", "22:00", "06:00");
            fill(sheet, member, 3, "P", "00:30", "06:00");
            fill(sheet, member, 4, "P", "22:00", "03:30");
        }).andExpect(status().isOk());
        assertThat(day(2).getCheckOutAt()).isEqualTo(at(3, "06:00"));
        assertThat(day(2).getStatus()).isEqualTo(DayStatus.PRESENT);
        assertThat(day(3).getCheckInAt()).isEqualTo(at(4, "00:30"));
        assertThat(day(3).getLateMinutes()).isEqualTo(150);
        assertThat(day(4).getStatus()).isEqualTo(DayStatus.HALF_DAY);
        upload(sheet -> { }).andExpect(jsonPath("$.data.daysChanged").value(0));
    }

    @Test
    void oneDayIsWrittenByHand() throws Exception {
        write(2, "status", "PRESENT", "workMode", "HOME", "checkInAt", at(2, "09:30"), "checkOutAt", at(2, "13:00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("HALF_DAY"))
                .andExpect(jsonPath("$.data.workMode").value("HOME"))
                .andExpect(jsonPath("$.data.correctedBy.id").value(manager.getId()));
        write(2, "status", "HALF_DAY", "checkInAt", at(2, "09:30"), "checkOutAt", at(2, "18:30"))
                .andExpect(jsonPath("$.data.status").value("PRESENT"));
        write(2, "status", "HOLIDAY").andExpect(jsonPath("$.data.status").value("HOLIDAY"));
        write(2).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("PRESENT"));
        write(2, "status", "PRESENT").andExpect(jsonPath("$.data.checkInAt").isEmpty());
        write(2).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        assertThat(day(2)).isNull();

        write(3, "status", "WEEKEND").andExpect(status().isBadRequest());
        write(3, "status", "ABSENT", "checkInAt", at(3, "09:30")).andExpect(status().isBadRequest());
        write(3, "status", "PRESENT", "checkOutAt", at(3, "09:30")).andExpect(status().isBadRequest());
        write(3, "status", "PRESENT", "checkInAt", at(4, "09:30")).andExpect(status().isBadRequest());
        write(3, "status", "PRESENT", "breaks", List.of(new WorkBreak(at(3, "13:00"), at(3, "14:00"))))
                .andExpect(status().isBadRequest());
        write(3, "status", "ABSENT", "date", LocalDate.now(zone).plusDays(3)).andExpect(status().isBadRequest());
        write(3, "status", "ABSENT", "userId", -1).andExpect(status().isNotFound());
        write(3, "status", "ABSENT", "userId", manager.getId()).andExpect(status().isForbidden());
        write(3, "date", null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.date").exists());
    }

    @Test
    void needsThePermissionToManage() throws Exception {
        byte[] file = template(MONTH);
        actAs(manager, "ATTENDANCE_VIEW", "ATTENDANCE_APPROVE");
        mvc.perform(get(URL + "/template").accept(MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.success").value(false));
        upload(file).andExpect(status().isForbidden());
        write(2, "status", "PRESENT").andExpect(status().isForbidden());
    }

    @Test
    void aLaterHolidayOrLeaveTakesThePlaceOfAnAbsence() {
        Attendance absent = rules.newDay(member, MONTH.atDay(2), null, WorkMode.OFFICE);
        absent.mark(DayStatus.ABSENT);
        rules.calculate(absent);
        attendance.saveAndFlush(absent);
        rules.recalculate(member.getId(), MONTH.atDay(1), MONTH.atEndOfMonth());
        assertThat(day(2).getStatus()).isEqualTo(DayStatus.ABSENT); // without leave nothing changes
        holidays.saveAndFlush(new Holiday(MONTH.atDay(2), "Zq"));
        rules.recalculateHoliday(MONTH.atDay(2));
        assertThat(day(2)).isNull();
    }
}
