package com.example.project_management_backend.feature.heartbeat.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.logging.StartupLogger;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.lang.management.ManagementFactory;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public on purpose: monitoring tools call it without logging in, so it must not reveal anything sensitive. */
@Slf4j
@Tag(name = "Heartbeat", description = "Is the application running?")
@RestController
@RequiredArgsConstructor
public class HeartbeatController {

    public static final String PATH = "/api/v1/heartbeat";
    private static final int DB_CHECK_SECONDS = 3;

    private final Environment environment;
    private final DataSource dataSource;

    public record Heartbeat(String status, String environment, String database, long uptimeSeconds) {
    }

    @Operation(summary = "Check that the application and its database are working")
    @GetMapping(PATH)
    public ResponseEntity<ApiResponse<Heartbeat>> heartbeat() {
        boolean databaseUp = isDatabaseUp();
        String status = databaseUp ? "UP" : "DOWN";
        Heartbeat heartbeat = new Heartbeat(status, StartupLogger.environmentName(environment), status,
                ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
        return databaseUp
                ? ResponseEntity.ok(ApiResponse.success("Application is running", heartbeat))
                : ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(ApiResponse.error("Database is not reachable", heartbeat));
    }

    private boolean isDatabaseUp() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(DB_CHECK_SECONDS);
        } catch (SQLException e) {
            log.warn("Heartbeat: database is not reachable: {}", e.getMessage());
            return false;
        }
    }
}
