package com.example.project_management_backend.feature.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.mail.MailService;
import com.example.project_management_backend.feature.auth.entity.RefreshToken;
import com.example.project_management_backend.feature.auth.repository.RefreshTokenRepository;
import com.example.project_management_backend.feature.permission.repository.PermissionRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Real login flow against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AuthApiTest {

    private static final String PASSWORD = "Test@12345";

    @MockitoBean MailService mail; // not set up, whatever the properties say
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired RoleRepository roles;
    @Autowired PermissionRepository permissions;
    @Autowired UserRepository users;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    Role role;
    User user;

    @BeforeEach
    void setUp() {
        role = new Role("Test Auth Role", null, 3);
        role.addPermissions(permissions.findAll().stream().filter(p -> p.getCode().equals("ROLE_VIEW")).toList());
        roles.saveAndFlush(role);
        user = users.saveAndFlush(new User(
                "Test User", "test.auth", "test.auth@example.com", passwordEncoder.encode(PASSWORD), role));
    }

    private ResultActions send(String path, Map<String, String> body) throws Exception {
        return mvc.perform(post("/api/v1/auth/" + path)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private ResultActions login(String username, String password) throws Exception {
        return send("login", Map.of("username", username, "password", password));
    }

    private JsonNode tokens(ResultActions result) throws Exception {
        return json.readTree(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data");
    }

    private ResultActions getWith(String accessToken, String url) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + accessToken));
    }

    @Test
    void loginGivesTokenThatOpensTheApi() throws Exception {
        String token = tokens(login("test.auth", PASSWORD)).path("accessToken").asText();

        getWith(token, "/api/v1/roles").andExpect(status().isOk());
        getWith(token, "/api/v1/auth/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("test.auth"))
                .andExpect(jsonPath("$.data.permissions", hasItem("ROLE_VIEW")))
                .andExpect(content().string(not(containsString("$2a$"))));
    }

    @Test
    void loginAcceptsEmailAndIgnoresCase() throws Exception {
        login("TEST.AUTH@example.com", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void wrongPasswordAndUnknownUserLookTheSame() throws Exception {
        String expected = "Wrong username or password";
        login("test.auth", "nope").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(expected));
        login("nobody", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(expected));
    }

    private void failThreeTimes(String username) throws Exception {
        login(username, "nope").andExpect(status().isUnauthorized());
        login(username, "nope").andExpect(status().isUnauthorized());
        login(username, "nope").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Too many wrong passwords. Try again in 60 minutes"));
    }

    @Test
    void threeWrongPasswordsLockTheAccountForOneHour() throws Exception {
        failThreeTimes("test.auth");
        login("test.auth", PASSWORD).andExpect(status().isTooManyRequests());
        login("TEST.AUTH@example.com", PASSWORD).andExpect(status().isTooManyRequests());

        jdbc.update("update login_failures set last_failure_at = now() - interval '59 minutes 30 seconds'");
        login("test.auth", PASSWORD).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("Too many wrong passwords. Try again in 1 minute"));
        jdbc.update("update login_failures set last_failure_at = now() - interval '61 minutes'");
        login("test.auth", "nope").andExpect(status().isUnauthorized());
        login("test.auth", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void failedLoginIsLoggedWithoutWhatWasTyped(CapturedOutput output) throws Exception {
        login("test.auth", "typed-password");
        login("typed-username", "typed-password");
        assertThat(output).contains("Login failed: wrong password, userId=" + user.getId(),
                "Login failed: unknown username").doesNotContain("typed-");
    }

    @Test
    void usernameAndEmailShareTheCount() throws Exception {
        login("test.auth", "nope").andExpect(status().isUnauthorized());
        login("test.auth@example.com", "nope").andExpect(status().isUnauthorized());
        login("Test.Auth", "nope").andExpect(status().isTooManyRequests());
    }

    @Test
    void successfulLoginStartsTheCountAgain() throws Exception {
        for (int i = 0; i < 2; i++) {
            login("test.auth", "nope").andExpect(status().isUnauthorized());
            login("test.auth", "nope").andExpect(status().isUnauthorized());
            login("test.auth", PASSWORD).andExpect(status().isOk());
        }
    }

    @Test
    void unknownUserIsLockedTheSameWayAndOthersAreNot() throws Exception {
        failThreeTimes("nobody");
        login("NOBODY", "nope").andExpect(status().isTooManyRequests());
        login("test.auth", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void lockDoesNotEndSessionsAndANewPasswordRemovesIt() throws Exception {
        String token = tokens(login("test.auth", PASSWORD)).path("accessToken").asText();
        failThreeTimes("test.auth");
        getWith(token, "/api/v1/auth/me").andExpect(status().isOk());

        mvc.perform(patch("/api/v1/users/me/password").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                        Map.of("currentPassword", PASSWORD, "newPassword", "Other@12345"))))
                .andExpect(status().isOk());
        login("test.auth", "Other@12345").andExpect(status().isOk());
    }

    @Test
    void withoutValidTokenAnswersInCommonFormatAndShowsNoBrowserPopup() throws Exception {
        mvc.perform(get("/api/v1/roles"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Please log in"));
        getWith("garbage", "/api/v1/roles").andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void swaggerAndHeartbeatNeedNoToken() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/heartbeat")).andExpect(status().isOk());
    }

    @Test
    void deactivatedUserLosesAccessImmediately() throws Exception {
        JsonNode tokens = tokens(login("test.auth", PASSWORD));
        User stored = users.findById(user.getId()).orElseThrow();
        stored.setActive(false);
        users.saveAndFlush(stored);

        getWith(tokens.path("accessToken").asText(), "/api/v1/roles").andExpect(status().isUnauthorized());
        send("refresh", Map.of("refreshToken", tokens.path("refreshToken").asText())).andExpect(status().isUnauthorized());
        login("test.auth", PASSWORD).andExpect(status().isForbidden());
        login("test.auth", "nope").andExpect(status().isUnauthorized());
    }

    @Test
    void revokedPermissionAppliesToExistingToken() throws Exception {
        String token = tokens(login("test.auth", PASSWORD)).path("accessToken").asText();
        Role stored = roles.findById(role.getId()).orElseThrow();
        stored.removePermission(stored.getPermissions().iterator().next().getId());
        roles.saveAndFlush(stored);

        getWith(token, "/api/v1/roles").andExpect(status().isForbidden());
    }

    @Test
    void refreshTokenWorksOnceAndReuseEndsAllSessions() throws Exception {
        String first = tokens(login("test.auth", PASSWORD)).path("refreshToken").asText();
        String second = tokens(send("refresh", Map.of("refreshToken", first))).path("refreshToken").asText();
        assertThat(second).isNotEqualTo(first);

        send("refresh", Map.of("refreshToken", first)).andExpect(status().isUnauthorized());
        send("refresh", Map.of("refreshToken", second)).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        String refresh = tokens(login("test.auth", PASSWORD)).path("refreshToken").asText();
        send("logout", Map.of("refreshToken", refresh)).andExpect(status().isOk());
        send("refresh", Map.of("refreshToken", refresh)).andExpect(status().isUnauthorized());
        send("logout", Map.of("refreshToken", "unknown")).andExpect(status().isOk());
    }

    @Test
    void refreshTokenIsStoredOnlyAsHash() throws Exception {
        String refresh = tokens(login("test.auth", PASSWORD)).path("refreshToken").asText();
        assertThat(refreshTokens.findAll()).extracting(RefreshToken::getTokenHash).doesNotContain(refresh);
    }

    @Test
    void browserFrontendOnAnotherOriginMayCallTheApi() throws Exception {
        String origin = "https://frontend.example.com";
        mvc.perform(options("/api/v1/roles/1").header("Origin", origin)
                        .header("Access-Control-Request-Method", "PATCH")
                        .header("Access-Control-Request-Headers", "authorization, content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "*"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("PATCH")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("authorization")));
        // Errors need the header too, otherwise the browser hides them from the frontend
        mvc.perform(get("/api/v1/roles").header("Origin", origin))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", "*"));
    }

    @Test
    void loginInputIsValidated() throws Exception {
        send("login", Map.of()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }
}
