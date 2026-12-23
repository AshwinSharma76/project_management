package com.example.project_management_backend.feature.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.mail.MailService;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. No email is really sent. */
@SpringBootTest(properties = "app.password-reset.response-time=100ms")
@AutoConfigureMockMvc
@Transactional
class PasswordResetApiTest {

    private static final String EMAIL = "zq.reset@example.com";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;
    @MockitoBean MailService mail;

    User user;

    @BeforeEach
    void setUp() {
        Role role = roles.saveAndFlush(new Role("Test Re Role", null, 4));
        user = users.saveAndFlush(new User("Zq Reset", "zq.reset", EMAIL, encoder.encode("OldPass@123"), role));
        when(mail.isConfigured()).thenReturn(true);
    }

    private ResultActions call(String path, Map<String, String> body) throws Exception {
        return mvc.perform(post("/api/v1/auth/" + path)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private ResultActions forgot(String email) throws Exception {
        return call("forgot-password", Map.of("email", email));
    }

    private ResultActions reset(String code, String password) throws Exception {
        return call("reset-password", Map.of("email", EMAIL, "otp", code, "newPassword", password));
    }

    private ResultActions login(String password) throws Exception {
        return call("login", Map.of("username", "zq.reset", "password", password));
    }

    private String lastOtp() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mail, timeout(3000).atLeastOnce()).send(eq(EMAIL), any(), text.capture());
        Matcher code = Pattern.compile("is: ([0-9]{6})\\s").matcher(text.getValue());
        assertThat(code.find()).isTrue();
        return code.group(1);
    }

    @Test
    void codeSetsANewPasswordOnceAndEndsSessions() throws Exception {
        String session = json.readTree(login("OldPass@123").andReturn().getResponse().getContentAsString())
                .at("/data/refreshToken").asText();
        forgot(EMAIL.toUpperCase()).andExpect(status().isOk());
        String code = lastOtp();
        assertThat(jdbc.queryForList("select code_hash from password_reset_codes where user_id = ?",
                String.class, user.getId())).noneMatch(h -> h.contains(code));

        reset(code, "NewPass@123").andExpect(status().isOk());
        login("OldPass@123").andExpect(status().isUnauthorized());
        login("NewPass@123").andExpect(status().isOk());
        call("refresh", Map.of("refreshToken", session)).andExpect(status().isUnauthorized());
        reset(code, "Another@123").andExpect(status().isBadRequest());
    }

    @Test
    void answerDoesNotRevealWhoHasAnAccount() throws Exception {
        String known = forgot(EMAIL).andReturn().getResponse().getContentAsString();
        String unknown = forgot("zq.nobody@example.com").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(unknown).get("message")).isEqualTo(json.readTree(known).get("message"));
        verify(mail, timeout(3000).times(1)).send(any(), any(), any());

        doThrow(new MailSendException("down")).when(mail).send(any(), any(), any());
        forgot(EMAIL).andExpect(status().isOk());
    }

    @Test
    void deactivatedUserGetsNoCode() throws Exception {
        user.setActive(false);
        users.saveAndFlush(user);
        forgot(EMAIL).andExpect(status().isOk());
        verify(mail, never()).send(any(), any(), any());
    }

    @Test
    void wrongOrExpiredCodeIsRefused() throws Exception {
        forgot(EMAIL);
        reset(wrong(lastOtp()), "NewPass@123").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The OTP is wrong or has expired"));
        // The test shares one session with the application: forget the loaded OTP before changing it
        entityManager.flush();
        entityManager.clear();
        jdbc.update("update password_reset_codes set expires_at = now() - interval '1 second' where user_id = ?",
                user.getId());
        reset(lastOtp(), "NewPass@123").andExpect(status().isBadRequest());
        login("OldPass@123").andExpect(status().isOk());
    }

    @Test
    void codeOfOneUserDoesNotWorkForAnother() throws Exception {
        users.saveAndFlush(new User("Zq Other", "zq.other", "zq.other@example.com", "x", user.getRole()));
        forgot(EMAIL);
        call("reset-password", Map.of("email", "zq.other@example.com", "otp", lastOtp(),
                "newPassword", "NewPass@123")).andExpect(status().isBadRequest());
    }

    @Test
    void atMostFiveCodesPerHour() throws Exception {
        for (int i = 0; i < 7; i++) {
            forgot(EMAIL).andExpect(status().isOk());
        }
        verify(mail, timeout(3000).times(5)).send(eq(EMAIL), any(), any());
    }

    @Test
    void validatesInput() throws Exception {
        forgot("not an email").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.email").exists());
        forgot(EMAIL);
        String code = lastOtp();
        reset("12 456", "NewPass@123").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.otp").exists());
        reset(code, "short").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.newPassword").exists());
        reset(code, "NewPass@123").andExpect(status().isOk());
    }

    @Test
    void saysSoWhenNoMailServerIsSet() throws Exception {
        when(mail.isConfigured()).thenReturn(false);
        for (String email : List.of(EMAIL, "zq.nobody@example.com")) {
            forgot(email).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false));
        }
    }

    private static String wrong(String otp) {
        return (otp.charAt(0) == '9' ? '0' : '9') + otp.substring(1);
    }

    @Test
    void otpDiesAfterFiveWrongAttempts() throws Exception {
        forgot(EMAIL);
        String otp = lastOtp();
        for (int i = 0; i < 5; i++) {
            reset(wrong(otp), "NewPass@123").andExpect(status().isBadRequest());
        }
        reset(otp, "NewPass@123").andExpect(status().isBadRequest());
        login("OldPass@123").andExpect(status().isOk());
    }

    @Test
    void newOtpReplacesTheOldOne() throws Exception {
        forgot(EMAIL);
        String first = lastOtp();
        forgot(EMAIL);
        verify(mail, timeout(3000).times(2)).send(eq(EMAIL), any(), any());
        String second = lastOtp();
        if (!first.equals(second)) {
            reset(first, "NewPass@123").andExpect(status().isBadRequest());
        }
        reset(second, "NewPass@123").andExpect(status().isOk());
    }

    @Test
    void atMostTenOtpsPerDay() throws Exception {
        for (int i = 0; i < 12; i++) {
            forgot(EMAIL).andExpect(status().isOk());
            jdbc.update("update password_reset_codes set created_at = created_at - interval '61 minutes' "
                    + "where user_id = ? and created_at > now() - interval '61 minutes'", user.getId());
        }
        verify(mail, timeout(3000).times(10)).send(eq(EMAIL), any(), any());
    }
}
