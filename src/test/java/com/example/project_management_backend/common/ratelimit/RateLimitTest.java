package com.example.project_management_backend.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.JwtService;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** The limits of the real application, only smaller. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@DirtiesContext
@TestPropertySource(properties = {"app.rate-limit.enabled=true", "app.rate-limit.login-per-minute=3",
    "app.rate-limit.anonymous-per-minute=5", "app.rate-limit.read-per-minute=4", "app.rate-limit.write-per-minute=2",
    "app.rate-limit.client-address-header=X-Forwarded-For"})
class RateLimitTest {

    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired SharedRateLimit shared;
    @Autowired JdbcTemplate jdbc;

    String first;
    String second;

    @BeforeEach
    void setUp() {
        Role role = roles.saveAndFlush(new Role("Test Limit Role", null, 5));
        first = "Bearer " + jwt.createAccessToken(
                users.saveAndFlush(new User("L One", "zq.limit1", "zq.limit1@example.com", "x", role)).getId());
        second = "Bearer " + jwt.createAccessToken(
                users.saveAndFlush(new User("L Two", "zq.limit2", "zq.limit2@example.com", "x", role)).getId());
    }

    private ResultActions from(String address, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("X-Forwarded-For", address));
    }

    private static MockHttpServletRequestBuilder login(String uri) {
        return post(URI.create(uri)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"zq.nobody" + System.nanoTime() + "\",\"password\":\"x\"}");
    }

    private static void refused(ResultActions result) throws Exception {
        String seconds = result.andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.requestId").isNotEmpty()).andExpect(header().exists("Retry-After"))
                .andReturn().getResponse().getHeader("Retry-After");
        assertThat(Integer.parseInt(seconds)).isBetween(1, 60);
        result.andExpect(jsonPath("$.message").value("Too many requests. Please try again in " + seconds
                + (seconds.equals("1") ? " second" : " seconds")));
    }

    @Test
    void everyUserHasOwnLimitsForReadingAndChanging() throws Exception {
        for (int i = 0; i < 4; i++) {
            from("203.0.113.1", get("/api/v1/auth/me").header("Authorization", first)).andExpect(status().isOk());
        }
        refused(from("203.0.113.1", get("/api/v1/auth/me").header("Authorization", first)));
        refused(from("203.0.113.2", get("/api/v1/auth/me").header("Authorization", first)));
        from("203.0.113.1", get("/api/v1/auth/me").header("Authorization", second)).andExpect(status().isOk());

        for (int i = 0; i < 2; i++) {
            from("203.0.113.1", post("/api/v1/attendance/corrections").header("Authorization", first))
                    .andExpect(status().isBadRequest());
        }
        refused(from("203.0.113.1", post("/api/v1/attendance/corrections").header("Authorization", first)));
    }

    @Test
    void loginsAreLimitedByAddressHoweverTheUrlIsWritten() throws Exception {
        from("203.0.113.3", login("/api/v1/auth/login")).andExpect(status().isUnauthorized());
        from("203.0.113.3", login("/api/v1/auth/%6Cogin")).andExpect(status().isUnauthorized());
        from("203.0.113.3", login("/api/v1/auth/login").header("Authorization", first))
                .andExpect(status().isUnauthorized());
        refused(from("203.0.113.3", login("/api/v1/auth/%6Cogin")));
        refused(from("203.0.113.3", login("/api/v1/auth/reset-password")));
        from("203.0.113.4", login("/api/v1/auth/login")).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForList("select limit_key from rate_limits", String.class))
                .isNotEmpty().noneMatch(key -> key.contains("203.0"));
    }

    @Test
    void withoutAValidTokenTheAddressCounts() throws Exception {
        for (int i = 0; i < 5; i++) {
            from("203.0.113.5", get("/api/v1/auth/me").header("Authorization", "Bearer forged" + i))
                    .andExpect(status().isUnauthorized());
        }
        refused(from("203.0.113.5", get("/api/v1/auth/me")));
        from("203.0.113.5", get("/api/v1/auth/me").header("Authorization", first)).andExpect(status().isOk());
        for (int i = 0; i < 10; i++) {
            from("203.0.113.5", get("/api/v1/heartbeat")).andExpect(status().isOk());
        }
    }

    @Test
    void theBrowserMayReadWhenToTryAgain() throws Exception {
        from("203.0.113.6", get("/api/v1/heartbeat").header("Origin", "https://any.example.com"))
                .andExpect(header().string("Access-Control-Expose-Headers", "X-Request-Id, Retry-After, Content-Disposition"));
    }

    @Test
    void allInstancesShareTheCountInTheDatabase() {
        assertThat(shared.take("test:a", 2)).isZero();
        assertThat(shared.take("test:a", 2)).isZero();
        assertThat(shared.take("test:a", 2)).isBetween(Duration.ofMillis(1), Duration.ofMinutes(1));
        jdbc.update("update rate_limits set window_start = now() - interval '61 seconds' where limit_key = 'test:a'");
        assertThat(shared.take("test:b", 2)).isZero();
        assertThat(jdbc.queryForList("select 1 from rate_limits where limit_key = 'test:a'")).isEmpty();
        assertThat(shared.take("test:a", 2)).isZero();
    }
}
