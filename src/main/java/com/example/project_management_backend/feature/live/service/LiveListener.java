package com.example.project_management_backend.feature.live.service;

import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.service.impl.PostgresLiveEventPublisher;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Waits for changes from the database and passes them on, only while somebody has a stream open. It needs a database
 * connection of its own: LISTEN does not work through a connection pooler such as the one of Neon.
 */
@Slf4j
@Component
public class LiveListener implements SmartLifecycle {

    private static final int WAIT_MILLIS = 1000;
    /** Shorter than the time after which proxies cut off a silent connection. */
    private static final Duration PING_EVERY = Duration.ofSeconds(25);
    private static final int LONGEST_RETRY_SECONDS = 30;

    private final LiveStreams streams;
    private final LiveAudience audience;
    private final LivePresence presence;
    private final ObjectMapper json;
    private final String url;
    private final Properties properties = new Properties();
    private boolean threadRunning;
    private volatile boolean listening;
    private volatile boolean started;

    public LiveListener(LiveStreams streams, LiveAudience audience, LivePresence presence, ObjectMapper json,
            @Value("${spring.datasource.url}") String url, @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        this.streams = streams;
        this.audience = audience;
        this.presence = presence;
        this.json = json;
        this.url = url.replaceFirst("-pooler\\.", ".");
        properties.setProperty("user", username);
        properties.setProperty("password", password);
        properties.setProperty("ApplicationName", "live-updates");
        properties.setProperty("connectTimeout", "10");
        properties.setProperty("socketTimeout", "10");
    }

    /** Call it after a stream was opened. */
    public synchronized void ensureRunning() {
        if (started && !threadRunning) {
            threadRunning = true;
            Thread thread = new Thread(this::listen, "live-listener");
            thread.setDaemon(true);
            thread.start();
        }
    }

    public boolean isListening() {
        return listening;
    }

    private synchronized boolean isFinished() {
        if (started && !streams.isEmpty()) {
            return false;
        }
        threadRunning = false;
        return true;
    }

    private void listen() {
        int retrySeconds = 1;
        while (!isFinished()) {
            try (Connection connection = DriverManager.getConnection(url, properties)) {
                execute(connection, "LISTEN " + PostgresLiveEventPublisher.CHANNEL);
                log.info("Live updates started");
                retrySeconds = 1;
                listening = true;
                // After an interruption this also makes the clients load what they missed
                streams.sendReady();
                passOn(connection);
                log.info("Live updates paused, nobody is connected");
            } catch (SQLException | RuntimeException e) {
                log.warn("Live updates interrupted, next try in {} s: {}", retrySeconds, e.toString());
                pause(retrySeconds);
                retrySeconds = Math.min(retrySeconds * 2, LONGEST_RETRY_SECONDS);
            } finally {
                listening = false;
            }
        }
    }

    private void passOn(Connection connection) throws SQLException {
        PGConnection postgres = connection.unwrap(PGConnection.class);
        Instant nextPing = Instant.now().plus(PING_EVERY);
        Set<Long> known = Set.of();
        while (started && !streams.isEmpty()) {
            PGNotification[] notifications = postgres.getNotifications(WAIT_MILLIS);
            boolean ping = Instant.now().isAfter(nextPing);
            if (ping) {
                execute(connection, "SELECT 1"); // fails when the connection is dead
                nextPing = Instant.now().plus(PING_EVERY);
            }
            Set<Long> userIds = streams.userIds();
            if (ping || notifications != null && notifications.length > 0) {
                List<LiveEvent> events = read(notifications);
                // The ping also finds out who may no longer sign in, so it looks at everybody
                Set<Long> asked = ping ? userIds : LiveAudience.concerned(userIds, events);
                if (!asked.isEmpty()) {
                    streams.send(audience.find(asked, events), asked, ping);
                }
            }
            updatePresence(userIds, known, ping);
            known = userIds;
            streams.closeExpired();
        }
    }

    /** Without it only the green dot is wrong, so the live updates go on. */
    private void updatePresence(Set<Long> userIds, Set<Long> known, boolean all) {
        Set<Long> seen = new HashSet<>(userIds);
        if (!all) {
            seen.removeAll(known);
        }
        try {
            if (!seen.isEmpty()) {
                presence.seen(seen);
            }
            if (all) {
                presence.findGone();
            }
        } catch (RuntimeException e) {
            log.warn("Online status not updated: {}", e.toString());
        }
    }

    private List<LiveEvent> read(PGNotification[] notifications) {
        List<LiveEvent> events = new ArrayList<>();
        for (PGNotification notification : notifications == null ? new PGNotification[0] : notifications) {
            try {
                events.add(json.readValue(notification.getParameter(), LiveEvent.class));
            } catch (JsonProcessingException e) {
                // For example from another version of the application during a deployment
                log.warn("Unknown live event ignored: {}", e.getClass().getSimpleName());
            }
        }
        return events;
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private void pause(int seconds) {
        for (int i = 0; i < seconds && started; i++) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    @Override
    public void start() {
        started = true;
    }

    /** Runs before the web server stops, which would otherwise wait for the open streams. */
    @Override
    public void stop() {
        started = false;
        streams.closeAll();
    }

    @Override
    public boolean isRunning() {
        return started;
    }
}
