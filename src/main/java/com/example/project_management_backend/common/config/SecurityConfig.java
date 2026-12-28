package com.example.project_management_backend.common.config;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.filter.RateLimitFilter;
import com.example.project_management_backend.common.filter.RequestLoggingFilter;
import com.example.project_management_backend.common.ratelimit.RateLimiter;
import com.example.project_management_backend.common.security.JwtAuthenticationFilter;
import com.example.project_management_backend.feature.auth.service.AuthService;
import com.example.project_management_backend.feature.heartbeat.controller.HeartbeatController;
import com.example.project_management_backend.feature.job.controller.JobController;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
public class SecurityConfig {

    /** Reachable without a token. Everything else, including new endpoints, needs one. */
    public static final String[] PUBLIC_API = {
        HeartbeatController.PATH, JobController.PATH,
        "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout",
        "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password"};
    private static final String[] PUBLIC_PAGES = {
        "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", "/error"};

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthService authService, RateLimiter rateLimiter,
            AuthenticationEntryPoint authenticationEntryPoint,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) throws Exception {
        return http
                // Tokens travel in a header, never in a cookie, so CSRF does not apply
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        // The end of a stream; the request itself was checked when it came in
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers(PUBLIC_API).permitAll()
                        .requestMatchers(PUBLIC_PAGES).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(authenticationEntryPoint))
                .addFilterBefore(new JwtAuthenticationFilter(authService, exceptionResolver),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new RateLimitFilter(rateLimiter, exceptionResolver), JwtAuthenticationFilter.class)
                .build();
    }

    /** Credentials stay off: tokens travel in a header, so cookies never need to cross origins. */
    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(allowedOrigins);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("*"));
        cors.setExposedHeaders(List.of(RequestLoggingFilter.REQUEST_ID_HEADER, HttpHeaders.RETRY_AFTER,
                HttpHeaders.CONTENT_DISPOSITION));
        cors.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    /** 401 in the common format. Without a WWW-Authenticate header the browser shows no login popup. */
    @Bean
    AuthenticationEntryPoint authenticationEntryPoint(ObjectMapper json) {
        return (request, response, e) -> {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            json.writeValue(response.getWriter(), ApiResponse.error("Please log in"));
        };
    }

    @Bean
    static PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
