package com.example.project_management_backend.access;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.HeartbeatController;
import com.example.project_management_backend.role.RoleController;
import com.example.project_management_backend.role.RoleService;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The shared login used outside dev. */
@WebMvcTest({RoleController.class, HeartbeatController.class})
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "app.require-login=true", "spring.security.user.name=tester", "spring.security.user.password=test-only"})
class SecurityConfigTest {

    @Autowired MockMvc mvc;
    @MockitoBean RoleService roleService;
    @MockitoBean(answers = Answers.RETURNS_DEEP_STUBS) DataSource dataSource;

    @Test
    void rejectsMissingOrWrongLogin() throws Exception {
        mvc.perform(get("/api/v1/roles")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/roles/1/permissions/1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/roles").with(httpBasic("tester", "wrong"))).andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsTheConfiguredLogin() throws Exception {
        mvc.perform(get("/api/v1/roles").with(httpBasic("tester", "test-only"))).andExpect(status().isOk());
    }

    @Test
    void heartbeatNeedsNoLogin() throws Exception {
        // 503 because the mocked database is not valid; the point is that it is not 401
        mvc.perform(get("/api/v1/heartbeat")).andExpect(status().isServiceUnavailable());
    }
}
