package com.example.project_management_backend.access;

import com.example.project_management_backend.auth.AuthService;
import com.example.project_management_backend.auth.JwtAuthenticationFilter;
import com.example.project_management_backend.common.ApiResponse;
import com.example.project_management_backend.common.HeartbeatController;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    /** Reachable without a token. Everything else, including new endpoints, needs one. */
    public static final String[] PUBLIC_API = {
        HeartbeatController.PATH, "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout"};
    private static final String[] PUBLIC_PAGES = {
        "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", "/error"};

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthService authService,
            AuthenticationEntryPoint authenticationEntryPoint) throws Exception {
        return http
                // Tokens travel in a header, never in a cookie, so CSRF does not apply
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(PUBLIC_API).permitAll()
                        .requestMatchers(PUBLIC_PAGES).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(authenticationEntryPoint))
                .addFilterBefore(new JwtAuthenticationFilter(authService), UsernamePasswordAuthenticationFilter.class)
                .build();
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
