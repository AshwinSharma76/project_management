package com.example.project_management_backend.common.filter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@ExtendWith(OutputCaptureExtension.class)
class RequestLoggingFilterTest {

    private static void send(String uri, int status) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        new RequestLoggingFilter().doFilter(new MockHttpServletRequest("GET", uri), response,
                (req, res) -> response.setStatus(status));
        assertThat(response.getHeader("X-Request-Id")).isNotBlank();
    }

    @Test
    void logsApiRequests(CapturedOutput output) throws Exception {
        send("/api/v1/roles", 200);
        assertThat(output).contains("GET /api/v1/roles -> 200");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs", "/v3/api-docs/swagger-config",
            "/api/v1/heartbeat"})
    void doesNotLogRoutineRequests(String uri, CapturedOutput output) throws Exception {
        send(uri, 200);
        assertThat(output).doesNotContain(uri);
    }

    @Test
    void stillLogsSwaggerFailures(CapturedOutput output) throws Exception {
        send("/v3/api-docs", 500);
        assertThat(output).contains("GET /v3/api-docs -> 500");
    }
}
