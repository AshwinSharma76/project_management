package com.example.project_management_backend.common.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.config.SecurityConfig;
import com.example.project_management_backend.feature.auth.service.AuthService;
import com.example.project_management_backend.feature.role.controller.RoleController;
import com.example.project_management_backend.feature.role.service.RoleService;
import jakarta.servlet.RequestDispatcher;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer only: no database needed. */
@WebMvcTest({RoleController.class, ApiErrorController.class})
@Import(SecurityConfig.class)
@ExtendWith(OutputCaptureExtension.class)
@WithMockUser
class ApiExceptionHandlerTest {

    @Autowired MockMvc mvc;
    @MockitoBean AuthService authService;
    @MockitoBean RoleService roleService;

    @Test
    void unexpectedErrorIsLoggedButNotLeaked(CapturedOutput output) throws Exception {
        when(roleService.list()).thenThrow(new IllegalStateException("internal-detail"));

        String requestId = mvc.perform(get("/api/v1/roles"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("internal-detail"))))
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andReturn().getResponse().getHeader("X-Request-Id");

        assertThat(output).contains("internal-detail", "requestId=" + requestId, "GET /api/v1/roles -> 500");
    }

    @Test
    void databaseConstraintIsConflictWithoutSqlDetails() throws Exception {
        when(roleService.list()).thenThrow(new DataIntegrityViolationException("uk_roles_name"));
        mvc.perform(get("/api/v1/roles"))
                .andExpect(status().isConflict())
                .andExpect(content().string(not(containsString("uk_roles_name"))));
    }

    @Test
    void userInputCannotForgeLogLines(CapturedOutput output) throws Exception {
        when(roleService.create(any())).thenThrow(new ConflictException("bad\nFORGED line"));
        mvc.perform(post("/api/v1/roles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"x\",\"level\":3}")).andExpect(status().isConflict());
        assertThat(output).contains("bad_FORGED line");
    }

    @Test
    void submittedValuesAreNotLogged(CapturedOutput output) throws Exception {
        mvc.perform(post("/api/v1/roles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"x\",\"level\":\"private-value\"}")).andExpect(status().isBadRequest());
        assertThat(output).contains("400 HttpMessageNotReadableException").doesNotContain("private-value");
    }

    @Test
    void springErrorsUseTheSameFormat() throws Exception {
        mvc.perform(get("/api/v1/roles/abc"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.success").value(false));
        mvc.perform(get("/api/v1/nothing-here"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.success").value(false));
        mvc.perform(delete("/api/v1/roles"))
                .andExpect(status().isMethodNotAllowed()).andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void successAndErrorHaveTheSameFields() throws Exception {
        String[] fields = {"success", "message", "data", "errors", "requestId", "timestamp"};
        when(roleService.list()).thenReturn(List.of());
        mvc.perform(get("/api/v1/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.keys()", containsInAnyOrder(fields)));
        mvc.perform(post("/api/v1/roles").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.name").isNotEmpty())
                .andExpect(jsonPath("$.keys()", containsInAnyOrder(fields)));
    }

    @Test
    void errorsOutsideControllersUseTheSameFormat() throws Exception {
        mvc.perform(get("/error").requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 400))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Bad Request"));
    }
}
