package com.example.project_management_backend.feature.chat.repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Who is in a direct chat or a group, and how far everybody has read. */
@Repository
@RequiredArgsConstructor
public class ChatMemberRepository {

    private final JdbcTemplate jdbc;

    /** @param fromId only later messages can be seen */
    public record Member(Long userId, boolean admin, long fromId) {
    }

    public Optional<Member> find(Long roomId, Long userId) {
        return jdbc.query("select user_id, admin, from_id from chat_members where room_id = ? and user_id = ?",
                (rs, i) -> new Member(rs.getLong(1), rs.getBoolean(2), rs.getLong(3)), roomId, userId)
                .stream().findFirst();
    }

    /** The longest members first. */
    public List<Member> findAll(Long roomId) {
        return jdbc.query("select user_id, admin, from_id from chat_members where room_id = ? "
                + "order by joined_at, user_id",
                (rs, i) -> new Member(rs.getLong(1), rs.getBoolean(2), rs.getLong(3)), roomId);
    }

    /** @return false when the user is a member already */
    public boolean add(Long roomId, Long userId, boolean admin, long fromId) {
        return jdbc.update("insert into chat_members (room_id, user_id, admin, from_id, last_read_id) "
                + "values (?, ?, ?, ?, ?) on conflict do nothing", roomId, userId, admin, fromId, fromId) == 1;
    }

    public boolean remove(Long roomId, Long userId) {
        return jdbc.update("delete from chat_members where room_id = ? and user_id = ?", roomId, userId) == 1;
    }

    public void makeAdmin(Long roomId, Long userId) {
        jdbc.update("update chat_members set admin = true where room_id = ? and user_id = ?", roomId, userId);
    }

    /** Every group whose only administrator is this user gets the longest active member as another one. */
    public void passOnGroups(Long userId) {
        jdbc.update("""
                update chat_members c set admin = true
                from (select distinct on (m.room_id) m.room_id, m.user_id
                      from chat_members m join users u on u.id = m.user_id
                      where u.active and m.user_id <> ? and m.room_id in
                          (select g.room_id from chat_members g join chat_rooms r on r.id = g.room_id
                           where g.user_id = ? and g.admin and r.type = 'GROUP')
                      and not exists (select 1 from chat_members o join users ou on ou.id = o.user_id
                           where o.room_id = m.room_id and o.admin and o.user_id <> ? and ou.active)
                      order by m.room_id, m.joined_at, m.user_id) next
                where c.room_id = next.room_id and c.user_id = next.user_id""", userId, userId, userId);
    }

    /**
     * Never goes back.
     *
     * @return false when nothing changed
     */
    public boolean markRead(Long roomId, Long userId, long messageId) {
        return jdbc.update("update chat_members set last_read_id = ? where room_id = ? and user_id = ? "
                + "and last_read_id < ?", messageId, roomId, userId, messageId) == 1;
    }

    /** The same for the room of a project, where people have no entry before they read. */
    public boolean markProjectRead(Long roomId, Long userId, long messageId) {
        return jdbc.update("insert into chat_members (room_id, user_id, last_read_id) values (?, ?, ?) "
                + "on conflict (room_id, user_id) do update set last_read_id = excluded.last_read_id "
                + "where chat_members.last_read_id < excluded.last_read_id", roomId, userId, messageId) == 1;
    }

    /** For each of these users the people they have written with who are online. Leaves out the administrator. */
    public Map<Long, Set<Long>> findOnlinePartners(Collection<Long> userIds) {
        Map<Long, Set<Long>> partners = new HashMap<>();
        jdbc.query("select a.user_id, b.user_id from chat_members a "
                + "join users u on u.id = a.user_id join roles ur on ur.id = u.role_id and ur.level > 1 "
                + "join chat_rooms r on r.id = a.room_id and r.type = 'DIRECT' and r.last_message_id > 0 "
                + "join chat_members b on b.room_id = a.room_id and b.user_id <> a.user_id "
                + "join user_presence p on p.user_id = b.user_id and p.online where a.user_id = any(?)",
                rs -> {
                    partners.computeIfAbsent(rs.getLong(1), id -> new LinkedHashSet<>()).add(rs.getLong(2));
                }, (Object) userIds.toArray(Long[]::new));
        return partners;
    }
}
