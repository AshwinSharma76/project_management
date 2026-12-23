package com.example.project_management_backend.common.security;

import com.example.project_management_backend.common.filter.RequestLoggingFilter;
import com.example.project_management_backend.feature.auth.service.AuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Reads "Authorization: Bearer ..."; without a valid token the request simply stays anonymous. */
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";

    private final AuthService authService;
    private final HandlerExceptionResolver exceptionResolver;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(PREFIX)) {
            try {
                authService.authenticate(header.substring(PREFIX.length()).trim()).ifPresent(this::signIn);
            } catch (RuntimeException e) {
                // For example without a database. Errors in filters do not reach ApiExceptionHandler by themselves.
                if (exceptionResolver.resolveException(request, response, null, e) == null) {
                    throw e;
                }
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private void signIn(Actor actor) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of()));
        SecurityContextHolder.setContext(context);
        MDC.put(RequestLoggingFilter.USER_ID, String.valueOf(actor.userId()));
    }
}
