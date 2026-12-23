package com.example.project_management_backend.common.logging;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Logs a short summary once the application is ready: environment, database and address. */
@Slf4j
@Component
@RequiredArgsConstructor
public class StartupLogger {

    private final Environment environment;
    private final DataSource dataSource;

    @EventListener(ApplicationReadyEvent.class)
    public void logSummary() {
        String address = "http://" + environment.getProperty("server.address", "localhost")
                + ":" + environment.getProperty("local.server.port", environment.getProperty("server.port", "8080"));

        log.info("============================================================");
        log.info("Environment : {}", environmentName(environment));
        logDatabase();
        log.info("Application : {} started successfully", environment.getProperty("spring.application.name"));
        log.info("Swagger     : {}/swagger-ui.html", address);
        log.info("============================================================");
    }

    public static String environmentName(Environment environment) {
        String[] active = environment.getActiveProfiles();
        String[] profiles = active.length > 0 ? active : environment.getDefaultProfiles();
        return String.join(", ", profiles).toUpperCase();
    }

    private void logDatabase() {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData db = connection.getMetaData();
            // Parameters after '?' are dropped because a JDBC URL may carry a password there.
            String location = db.getURL().replaceFirst("^jdbc:\\w+://", "").replaceFirst("\\?.*$", "");
            log.info("Database    : connected successfully to {} ({} {})",
                    location, db.getDatabaseProductName(), db.getDatabaseProductVersion());
        } catch (SQLException e) {
            log.error("Database    : connection FAILED", e);
        }
    }
}
