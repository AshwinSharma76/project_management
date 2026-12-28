package com.example.project_management_backend.feature.notification.repository;

import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Mentions in chats. One statement for everybody, because "all" can be hundreds of people. */
@Repository
@RequiredArgsConstructor
public class ChatNotificationRepository {

    private final JdbcTemplate jdbc;

    public void add(Collection<Long> userIds, Long roomId, Long messageId, Long actorId) {
        jdbc.update("insert into notifications (user_id, type, chat_room_id, chat_message_id, actor_id, created_at) "
                + "select id, 'CHAT_MENTION', ?, ?, ?, now() from users where id = any(?)",
                roomId, messageId, actorId, userIds.toArray(Long[]::new));
    }

    /** @return how many are gone */
    public int removeUpTo(Long userId, Long roomId, long messageId) {
        return jdbc.update("delete from notifications where chat_room_id = ? and user_id = ? and chat_message_id <= ?",
                roomId, userId, messageId);
    }

    /** @return how many are gone */
    public int remove(Long userId, Long messageId) {
        return jdbc.update("delete from notifications where chat_message_id = ? and user_id = ?", messageId, userId);
    }

    /** @return whose notification is gone */
    public List<Long> removeExcept(Long messageId, Collection<Long> userIds) {
        return jdbc.queryForList("delete from notifications where chat_message_id = ? and user_id <> all(?) "
                + "returning user_id", Long.class, messageId, userIds.toArray(Long[]::new));
    }
}
