package com.example.project_management_backend.common.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CircuitBreakerTest {

    private final Clock clock = mock(Clock.class);
    private Instant now = Instant.parse("2026-01-01T00:00:00Z");
    private CircuitBreaker breaker;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenAnswer(call -> now);
        breaker = new CircuitBreaker("test", 3, Duration.ofSeconds(10), clock);
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            assertThat(breaker.tryStart()).isTrue();
            breaker.failed();
        }
    }

    @Test
    void onlyFailuresInARowOpenIt() {
        fail(2);
        breaker.succeeded();
        fail(2);
        assertThat(breaker.pausedFor()).isEmpty();
        fail(1);
        assertThat(breaker.tryStart()).isFalse();
        assertThat(breaker.pausedFor()).contains(Duration.ofSeconds(10));
    }

    @Test
    void afterThePauseASingleCallIsTheTest() {
        fail(3);
        now = now.plusSeconds(10);
        assertThat(breaker.pausedFor()).isEmpty();
        assertThat(breaker.tryStart()).isTrue();
        assertThat(breaker.tryStart()).isFalse();

        breaker.failed();
        now = now.plusSeconds(9);
        assertThat(breaker.tryStart()).isFalse();
        now = now.plusSeconds(1);
        assertThat(breaker.tryStart()).isTrue();
        breaker.succeeded();
        assertThat(breaker.tryStart()).isTrue();
        fail(2);
        assertThat(breaker.tryStart()).isTrue();
    }

    @Test
    void callsFromBeforeThePauseDoNotMakeItLonger() {
        for (int i = 0; i < 4; i++) {
            assertThat(breaker.tryStart()).isTrue();
        }
        breaker.failed();
        breaker.failed();
        breaker.failed();
        now = now.plusSeconds(5);
        breaker.failed();
        assertThat(breaker.pausedFor()).contains(Duration.ofSeconds(5));
    }

    @Test
    void aTestThatNeverReportsDoesNotBlockForever() {
        fail(3);
        now = now.plusSeconds(10);
        assertThat(breaker.tryStart()).isTrue();
        now = now.plusSeconds(10);
        assertThat(breaker.tryStart()).isTrue();
    }

    @Test
    void databaseIsLeftAloneWhileItIsDownButNotWhenItIsJustBusy() throws Exception {
        HikariDataSource pool = mock(HikariDataSource.class);
        HikariPoolMXBean state = mock(HikariPoolMXBean.class);
        when(pool.getHikariPoolMXBean()).thenReturn(state);
        when(pool.getConnection()).thenThrow(new SQLTransientConnectionException("timeout"));
        GuardedDataSource database = new GuardedDataSource(pool, breaker);

        when(state.getTotalConnections()).thenReturn(5);
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(database::getConnection).isInstanceOf(SQLException.class).hasMessage("timeout");
        }
        when(state.getTotalConnections()).thenReturn(0);
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(database::getConnection).hasMessage("timeout");
        }
        assertThatThrownBy(database::getConnection).isInstanceOf(SQLTransientConnectionException.class)
                .hasMessage("circuit breaker is open");
        verify(pool, times(8)).getConnection();

        now = now.plusSeconds(10);
        Connection connection = mock(Connection.class);
        doReturn(connection).when(pool).getConnection();
        assertThat(database.getConnection()).isSameAs(connection);
        assertThat(database.getConnection()).isSameAs(connection);
    }
}
