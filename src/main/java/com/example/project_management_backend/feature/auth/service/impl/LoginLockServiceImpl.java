package com.example.project_management_backend.feature.auth.service.impl;

import com.example.project_management_backend.common.exception.TooManyRequestsException;
import com.example.project_management_backend.common.util.Sha256;
import com.example.project_management_backend.feature.auth.service.LoginLockService;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Stored in the database, so a restart or a second instance of the application does not reset the count. */
@Slf4j
@Service
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = TooManyRequestsException.class)
public class LoginLockServiceImpl implements LoginLockService {

    private final JdbcTemplate jdbc;
    private final int maxFailures;
    private final Duration lockTime;

    public LoginLockServiceImpl(JdbcTemplate jdbc, @Value("${app.login.max-wrong-passwords}") int maxFailures,
            @Value("${app.login.lock-time}") Duration lockTime) {
        this.jdbc = jdbc;
        this.maxFailures = maxFailures;
        this.lockTime = lockTime;
    }

    @Override
    public String requireUnlocked(Long userId, String username) {
        String key = userId == null ? "name:" + Sha256.hex(username.toLowerCase(Locale.ROOT)) : keyOf(userId);
        jdbc.query("select pg_advisory_xact_lock(hashtextextended(?, 0))", rs -> { }, key);
        List<Timestamp> locked = jdbc.queryForList("select last_failure_at from login_failures "
                + "where login_key = ? and failures >= ? and last_failure_at > ?",
                Timestamp.class, key, maxFailures, lockStart());
        if (!locked.isEmpty()) {
            throw locked(Duration.between(Instant.now(), locked.get(0).toInstant().plus(lockTime)));
        }
        return key;
    }

    @Override
    public void addFailure(String key) {
        Timestamp now = Timestamp.from(Instant.now());
        Integer failures = jdbc.queryForObject("insert into login_failures as f values (?, 1, ?) "
                + "on conflict (login_key) do update set last_failure_at = excluded.last_failure_at, "
                + "failures = case when f.last_failure_at > ? then f.failures + 1 else 1 end returning failures",
                Integer.class, key, now, lockStart());
        // Skips rows in use, so two logins cleaning up at the same time cannot block each other
        jdbc.update("delete from login_failures where login_key in (select login_key from login_failures "
                + "where last_failure_at <= ? for update skip locked)", lockStart());
        if (failures >= maxFailures) {
            log.warn("Login locked after {} wrong passwords: {}", failures, key);
            throw locked(lockTime);
        }
    }

    @Override
    public void clear(String key) {
        jdbc.update("delete from login_failures where login_key = ?", key);
    }

    @Override
    public void unlock(Long userId) {
        clear(keyOf(userId));
    }

    private static String keyOf(Long userId) {
        return "user:" + userId;
    }

    /** Failures before this time no longer count. */
    private Timestamp lockStart() {
        return Timestamp.from(Instant.now().minus(lockTime));
    }

    private static TooManyRequestsException locked(Duration left) {
        long minutes = Math.max(1, left.plusSeconds(59).toMinutes());
        return new TooManyRequestsException("Too many wrong passwords. Try again in " + minutes
                + (minutes == 1 ? " minute" : " minutes"), left);
    }
}
