package com.example.project_management_backend.feature.live.service;

import com.example.project_management_backend.feature.live.dto.Presence;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Somebody with an open live stream is online. All instances of the application write it into one table: for everybody
 * together and only every few seconds, not with each request.
 */
@Component
@RequiredArgsConstructor
public class LivePresence {

    /** SQL condition for the table user_presence p. Also right when no instance is left that could write "offline". */
    public static final String ONLINE =
            "coalesce(p.online and p.last_seen_at > now() - interval '60 seconds', false)";

    private final JdbcTemplate jdbc;
    private final List<PresenceListener> listeners;

    /** These users have a stream open right now. */
    @Transactional
    public void seen(Collection<Long> userIds) {
        Object ids = userIds.toArray(Long[]::new);
        // In the order of the ids, so that two instances cannot block each other
        jdbc.query("select user_id from user_presence where user_id = any(?) order by user_id for update",
                rs -> { }, ids);
        Set<Long> came = new HashSet<>(jdbc.queryForList("update user_presence set online = true, "
                + "last_seen_at = now() where user_id = any(?) "
                + "and (not online or last_seen_at <= now() - interval '60 seconds') returning user_id",
                Long.class, ids));
        came.addAll(jdbc.queryForList("insert into user_presence (user_id, online, last_seen_at) "
                + "select id, true, now() from users where id = any(?) order by id "
                + "on conflict do nothing returning user_id", Long.class, ids));
        jdbc.update("update user_presence set last_seen_at = now() where user_id = any(?) and last_seen_at < now()",
                ids);
        tell(came);
    }

    /** Whoever was not seen for a minute has left. A short interruption of the connection does not count. */
    @Transactional
    public void findGone() {
        tell(new HashSet<>(jdbc.queryForList("update user_presence set online = false where user_id in "
                + "(select user_id from user_presence where online and last_seen_at <= now() - interval '60 seconds' "
                + "order by user_id for update skip locked) returning user_id", Long.class)));
    }

    /** Has an entry for each of these users. */
    @Transactional(readOnly = true)
    public Map<Long, Presence> of(Collection<Long> userIds) {
        Map<Long, Presence> found = new HashMap<>();
        userIds.forEach(id -> found.put(id, new Presence(id, false, null)));
        jdbc.query("select p.user_id, " + ONLINE + ", p.last_seen_at from user_presence p where p.user_id = any(?)",
                rs -> {
                    Timestamp seen = rs.getTimestamp(3);
                    found.put(rs.getLong(1), new Presence(rs.getLong(1), rs.getBoolean(2), seen.toInstant()));
                }, (Object) userIds.toArray(Long[]::new));
        return found;
    }

    private void tell(Set<Long> userIds) {
        if (!userIds.isEmpty()) {
            listeners.forEach(l -> l.presenceChanged(userIds));
        }
    }
}
