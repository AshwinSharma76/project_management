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
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.ratelimit.RateLimiter;
import com.example.project_management_backend.feature.auth.service.AuthService;
import com.example.project_management_backend.feature.role.controller.RoleController;
import com.example.project_management_backend.feature.role.service.RoleService;
import jakarta.servlet.RequestDispatcher;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.hibernate.TransactionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.CannotCreateTransactionException;

/** Web layer only: no database needed. */
@WebMvcTest({RoleController.class, ApiErrorController.class})
@Import(SecurityConfig.class)
@ExtendWith(OutputCaptureExtension.class)
@WithMockUser
class ApiExceptionHandlerTest {

    @Autowired MockMvc mvc;
    @MockitoBean AuthService authService;
    @MockitoBean RateLimiter rateLimiter;
    @MockitoBean RoleService roleService;

    @Test
    void unexpectedErrorIsLoggedButNotLeaked(CapturedOutput output) throws Exception {
        when(roleService.list(any(), any())).thenThrow(new IllegalStateException("internal-detail"));

        String requestId = mvc.perform(get("/api/v1/roles"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("internal-detail"))))
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andReturn().getResponse().getHeader("X-Request-Id");

        assertThat(output).contains("internal-detail", "[" + requestId + "]", "GET /api/v1/roles -> 500");
    }

    static Stream<Arguments> exceptions() {
        return Stream.of(
                Arguments.of(new BadRequestException("m"), 400), Arguments.of(new UnauthorizedException("m"), 401),
                Arguments.of(new AccessDeniedException("m"), 403), Arguments.of(new NotFoundException("m"), 404),
                Arguments.of(new ConflictException("m"), 409), Arguments.of(new TooManyRequestsException("m"), 429),
                Arguments.of(new ServiceUnavailableException("m"), 503));
    }

    @ParameterizedTest
    @MethodSource("exceptions")
    void everyExceptionHasItsStatusAndMessage(RuntimeException e, int status) throws Exception {
        when(roleService.list(any(), any())).thenThrow(e);
        mvc.perform(get("/api/v1/roles")).andExpect(status().is(status))
                .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.message").value("m"));
    }

    @Test
    void unreachableDatabaseIsServiceUnavailable(CapturedOutput output) throws Exception {
        RuntimeException down =
                new CannotCreateTransactionException("x", new SQLTransientConnectionException("db-host"));
        when(roleService.list(any(), any())).thenThrow(down);
        mvc.perform(get("/api/v1/roles")).andExpect(status().isServiceUnavailable())
                .andExpect(content().string(not(containsString("db-host"))));

        // The same while the token is checked, before any controller is reached
        when(authService.authenticate("token")).thenThrow(down);
        mvc.perform(get("/api/v1/roles").header("Authorization", "Bearer token"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.success").value(false));
        assertThat(output).contains("503 database is not reachable: db-host").doesNotContain("\tat ");
    }

    @Test
    void connectionLostDuringARequestIsServiceUnavailable() throws Exception {
        when(roleService.list(any(), any())).thenThrow(new JpaSystemException(
                new TransactionException("Unable to rollback", new SQLException("Connection is closed"))));
        mvc.perform(get("/api/v1/roles")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void deadlockAsksToTryAgain() throws Exception {
        when(roleService.list(any(), any())).thenThrow(new CannotAcquireLockException("internal-detail"));
        mvc.perform(get("/api/v1/roles")).andExpect(status().isConflict())
                .andExpect(content().string(not(containsString("internal-detail"))));
    }

    @Test
    void requestLogNamesTheUser(CapturedOutput output) throws Exception {
        when(authService.authenticate("token")).thenReturn(Optional.of(new Actor(4711L, 1, Set.of())));
        mvc.perform(get("/api/v1/roles").header("Authorization", "Bearer token")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/roles")).andExpect(status().isOk());
        assertThat(output).containsPattern("GET /api/v1/roles -> 200 .*userId=4711")
                .containsPattern("GET /api/v1/roles -> 200 .*userId=-");
    }

    @Test
    void databaseConstraintIsConflictWithoutSqlDetails() throws Exception {
        when(roleService.list(any(), any())).thenThrow(new DataIntegrityViolationException("uk_roles_name"));
        mvc.perform(get("/api/v1/roles"))
                .andExpect(status().isConflict())
                .andExpect(content().string(not(containsString("uk_roles_name"))));
    }

    @Test
    void aRowDeletedAtTheSameMomentIsConflict() throws Exception {
        when(roleService.list(any(), any())).thenThrow(new OptimisticLockingFailureException("row"));
        mvc.perform(get("/api/v1/roles")).andExpect(status().isConflict());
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
                .content("{\"name\":\"x\",\"level\":\"private-value\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.level").value("has the wrong format"));
        assertThat(output).contains("400 HttpMessageNotReadableException [level]").doesNotContain("private-value");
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
        when(roleService.list(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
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
