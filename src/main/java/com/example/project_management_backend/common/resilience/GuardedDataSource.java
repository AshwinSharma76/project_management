package com.example.project_management_backend.common.resilience;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * The connection pool behind a circuit breaker. While the database is down a request fails at once instead of waiting
 * for a connection until the timeout, which would soon keep all threads busy.
 */
public class GuardedDataSource extends DelegatingDataSource {

    private final HikariDataSource pool;
    private final CircuitBreaker breaker;

    public GuardedDataSource(HikariDataSource pool, CircuitBreaker breaker) {
        super(pool);
        this.pool = pool;
        this.breaker = breaker;
    }

    @Override
    public Connection getConnection() throws SQLException {
        if (!breaker.tryStart()) {
            throw new SQLTransientConnectionException("circuit breaker is open");
        }
        try {
            Connection connection = pool.getConnection();
            breaker.succeeded();
            return connection;
        } catch (SQLException e) {
            if (hasNoConnections()) {
                breaker.failed();
            }
            throw e;
        }
    }

    /** With connections in the pool the database works and they are just all in use: no reason to refuse everybody. */
    private boolean hasNoConnections() {
        HikariPoolMXBean state = pool.getHikariPoolMXBean();
        return state == null || state.getTotalConnections() == 0;
    }
}
