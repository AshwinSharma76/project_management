package com.example.project_management_backend.common.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.env.MockEnvironment;

@ExtendWith(OutputCaptureExtension.class)
class StartupLoggerTest {

    private final MockEnvironment environment = new MockEnvironment();
    private final DataSource dataSource = mock(DataSource.class);
    private final StartupLogger startupLogger = new StartupLogger(environment, dataSource);

    @Test
    void logsActiveEnvironmentAndDatabaseWithoutUrlParameters(CapturedOutput output) throws SQLException {
        environment.setActiveProfiles("uat");
        environment.setProperty("spring.application.name", "my-app");
        Connection connection = mock(Connection.class, RETURNS_DEEP_STUBS);
        when(connection.getMetaData().getURL()).thenReturn("jdbc:postgresql://host/db?password=hidden-value");
        when(dataSource.getConnection()).thenReturn(connection);

        startupLogger.logSummary();

        assertThat(output)
                .contains("Environment : UAT", "connected successfully to host/db (", "my-app started successfully")
                .doesNotContain("hidden-value");
    }

    @Test
    void usesDefaultProfileAndReportsDatabaseFailure(CapturedOutput output) throws SQLException {
        environment.setDefaultProfiles("dev");
        when(dataSource.getConnection()).thenThrow(new SQLException("down"));

        startupLogger.logSummary();

        assertThat(output).contains("Environment : DEV", "connection FAILED").doesNotContain("connected successfully");
    }
}
