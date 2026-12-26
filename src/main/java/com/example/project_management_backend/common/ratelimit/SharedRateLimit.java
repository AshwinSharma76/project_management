package com.example.project_management_backend.common.ratelimit;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Counts requests per minute in the database, so that all instances of the application share one count. Costs a
 * database call, so it is only for the few endpoints where guessing passwords must not get easier with more instances.
 */
@Component
@RequiredArgsConstructor
public class SharedRateLimit {

    private final JdbcTemplate jdbc;

    private record Window(int hits, double secondsLeft) {
    }

    /** @return zero when the request is allowed, otherwise the time until the next one is */
    public Duration take(String key, int perMinute) {
        Window window = jdbc.queryForObject("insert into rate_limits as r values (?, now(), 1) "
                + "on conflict (limit_key) do update set "
                + "hits = case when r.window_start > now() - interval '1 minute' then r.hits + 1 else 1 end, "
                + "window_start = case when r.window_start > now() - interval '1 minute' "
                + "then r.window_start else now() end "
                + "returning hits, extract(epoch from window_start + interval '1 minute' - now())",
                (rs, i) -> new Window(rs.getInt(1), rs.getDouble(2)), key);
        if (window.hits() == 1) {
            // Skips rows in use, so two requests cleaning up at the same time cannot block each other
            jdbc.update("delete from rate_limits where limit_key in (select limit_key from rate_limits "
                    + "where window_start <= now() - interval '1 minute' for update skip locked)");
        }
        return window.hits() <= perMinute ? Duration.ZERO
                : Duration.ofMillis(Math.max(1, Math.round(window.secondsLeft() * 1000)));
    }
}
