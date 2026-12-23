package com.example.project_management_backend.feature.live.service.impl;

import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Uses NOTIFY of PostgreSQL, so every running instance of the application hears of the change. */
@Component
@RequiredArgsConstructor
public class PostgresLiveEventPublisher implements LiveEventPublisher {

    public static final String CHANNEL = "live_events";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(LiveEvent event) {
        try {
            jdbc.query("select pg_notify(?, ?)", rs -> { }, CHANNEL, json.writeValueAsString(event));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
