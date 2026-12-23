package com.example.project_management_backend.feature.leave.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything that changes leave waits here for each other. So two requests sent at the same moment cannot spend the
 * same balance, and a new holiday cannot miss a leave that is just being saved.
 */
@Component
@RequiredArgsConstructor
public class LeaveLock {

    private final JdbcTemplate jdbc;

    /** Released at the end of the transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire() {
        jdbc.query("select pg_advisory_xact_lock(hashtextextended('leave', 0))", rs -> { });
    }
}
