package com.example.project_management_backend.feature.user.service;

import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first account from app.super-admin.* when the users table is empty; does nothing afterwards. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SuperAdminInitializer implements ApplicationRunner {

    private static final int MIN_PASSWORD_LENGTH = 8;

    private final Environment environment;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            return;
        }
        String password = environment.getProperty("app.super-admin.password", "");
        if (password.length() < MIN_PASSWORD_LENGTH) {
            log.warn("Nobody can log in yet: set SUPER_ADMIN_PASSWORD (at least {} characters) and restart to create "
                    + "the first account", MIN_PASSWORD_LENGTH);
            return;
        }
        User user = new User("Super Admin",
                environment.getRequiredProperty("app.super-admin.username"),
                environment.getRequiredProperty("app.super-admin.email"),
                passwordEncoder.encode(password),
                roleRepository.findByNameIgnoreCase("Super Admin").orElseThrow());
        try {
            userRepository.saveAndFlush(user);
            log.info("First Super Admin account created: username={}", user.getUsername());
        } catch (DataIntegrityViolationException e) {
            log.info("First Super Admin account was already created by another instance");
        }
    }
}
