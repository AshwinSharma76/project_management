package com.example.project_management_backend.common.filter;

import com.example.project_management_backend.feature.heartbeat.controller.HeartbeatController;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request an id (in each log line and the X-Request-Id response header) and logs its outcome.
 * Bodies and query strings are deliberately not logged: they may carry passwords or personal data.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID = "requestId";
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString().substring(0, 8);
        long start = System.nanoTime();
        boolean completed = false;
        MDC.put(REQUEST_ID, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        try {
            chain.doFilter(request, response);
            completed = true;
        } finally {
            int status = completed ? response.getStatus() : 500;
            if (status >= 400 || !isRoutine(request.getRequestURI())) {
                log.info("{} {} -> {} ({} ms)", request.getMethod(), request.getRequestURI(), status,
                        (System.nanoTime() - start) / 1_000_000);
            }
            MDC.remove(REQUEST_ID);
        }
    }

    /** Swagger files and heartbeat polling would flood the log; only their failures are worth a line. */
    private static boolean isRoutine(String uri) {
        return uri.startsWith("/swagger-ui") || uri.startsWith("/v3/api-docs")
                || uri.equals(HeartbeatController.PATH);
    }
}
