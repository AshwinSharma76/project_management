package com.example.project_management_backend.feature.chat.repository;

import com.example.project_management_backend.feature.chat.entity.ChatRoom;
import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Who is mentioned by name in a message. "All" is a mark at the message itself. */
@Repository
@RequiredArgsConstructor
public class ChatMentionRepository {

    private final JdbcTemplate jdbc;

    public void replace(Long messageId, Collection<Long> userIds) {
        jdbc.update("delete from chat_mentions where message_id = ?", messageId);
        if (!userIds.isEmpty()) {
            jdbc.update("insert into chat_mentions (message_id, user_id) select ?, id from users where id = any(?)",
                    messageId, userIds.toArray(Long[]::new));
        }
    }

    public Set<Long> find(Long messageId) {
        return new HashSet<>(jdbc.queryForList("select user_id from chat_mentions where message_id = ?",
                Long.class, messageId));
    }

    /** By message; the username of the administrator is left out. */
    public Map<Long, List<UserSummary>> findAll(Collection<Long> messageIds) {
        Map<Long, List<UserSummary>> mentions = new HashMap<>();
        if (!messageIds.isEmpty()) {
            jdbc.query("select c.message_id, u.id, u.full_name, case when r.level > 1 then u.username end "
                    + "from chat_mentions c join users u on u.id = c.user_id join roles r on r.id = u.role_id "
                    + "where c.message_id = any(?) order by u.id",
                    rs -> {
                        mentions.computeIfAbsent(rs.getLong(1), id -> new ArrayList<>())
                                .add(new UserSummary(rs.getLong(2), rs.getString(3), rs.getString(4)));
                    }, (Object) messageIds.toArray(Long[]::new));
        }
        return mentions;
    }

    /** Everybody active in the chat who can see this message. */
    public Set<Long> findReaders(ChatRoom room, Long messageId) {
        String people = room.getType() == ChatType.PROJECT
                ? "select owner_id as user_id from projects where id = ? union "
                        + "select user_id from project_members where project_id = ?"
                : "select user_id from chat_members where room_id = ? and from_id < ?";
        Object[] params = room.getType() == ChatType.PROJECT
                ? new Object[] {room.getProject().getId(), room.getProject().getId(), messageId}
                : new Object[] {room.getId(), messageId, messageId};
        return new HashSet<>(jdbc.queryForList("select u.id from (" + people + ") p join users u on u.id = p.user_id "
                + "join roles r on r.id = u.role_id where u.active and r.active and not exists "
                + "(select 1 from chat_hidden_messages h where h.message_id = ? and h.user_id = u.id)",
                Long.class, params));
    }
}
