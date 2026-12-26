package com.example.project_management_backend.common.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.ratelimit.RateLimiter;
import com.example.project_management_backend.feature.auth.service.AuthService;
import com.example.project_management_backend.feature.heartbeat.controller.HeartbeatController;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Replacing * with a list of websites must really shut the others out. */
@WebMvcTest(HeartbeatController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = "app.cors.allowed-origins=https://one.example.com, http://localhost:3000")
class CorsRestrictionTest {

    @Autowired MockMvc mvc;
    @MockitoBean AuthService authService;
    @MockitoBean RateLimiter rateLimiter;
    @MockitoBean DataSource dataSource;

    private ResultActions preflight(String origin) throws Exception {
        return mvc.perform(options("/api/v1/heartbeat")
                .header("Origin", origin).header("Access-Control-Request-Method", "GET"));
    }

    @Test
    void onlyListedOriginsAreAllowed() throws Exception {
        for (String origin : new String[] {"https://one.example.com", "http://localhost:3000"}) {
            preflight(origin).andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin));
        }
        preflight("https://evil.example.com").andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
