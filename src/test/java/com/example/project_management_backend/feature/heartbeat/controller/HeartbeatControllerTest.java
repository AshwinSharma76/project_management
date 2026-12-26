package com.example.project_management_backend.feature.heartbeat.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.config.SecurityConfig;
import com.example.project_management_backend.common.ratelimit.RateLimiter;
import com.example.project_management_backend.feature.auth.service.AuthService;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HeartbeatController.class)
@Import(SecurityConfig.class)
class HeartbeatControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean AuthService authService;
    @MockitoBean RateLimiter rateLimiter;
    @MockitoBean DataSource dataSource;

    @Test
    void upWhenDatabaseAnswers() throws Exception {
        Connection connection = mock(Connection.class);
        when(connection.isValid(anyInt())).thenReturn(true);
        when(dataSource.getConnection()).thenReturn(connection);

        mvc.perform(get("/api/v1/heartbeat"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.data.environment").value("DEV"));
    }

    @Test
    void unavailableWithoutDetailsWhenDatabaseIsDown() throws Exception {
        when(dataSource.getConnection()).thenThrow(new SQLException("secret-host refused"));

        mvc.perform(get("/api/v1/heartbeat"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.database").value("DOWN"))
                .andExpect(content().string(not(containsString("secret-host"))));
    }
}
