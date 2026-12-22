package com.example.project_management_backend.access;

import com.example.project_management_backend.common.HeartbeatController;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    /**
     * TEMPORARY until Module 3 (Authentication) adds user accounts: one shared HTTP Basic login protects
     * everything except the heartbeat. Only the dev profile, bound to this machine, turns it off.
     */
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http, @Value("${app.require-login:true}") boolean requireLogin) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        if (requireLogin) {
            // "/error" renders the 401 itself in the common response format
            http.authorizeHttpRequests(a -> a
                            .requestMatchers(HeartbeatController.PATH, "/error").permitAll()
                            .anyRequest().authenticated())
                    .httpBasic(Customizer.withDefaults());
        } else {
            http.authorizeHttpRequests(a -> a.anyRequest().permitAll());
        }
        return http.build();
    }
}
