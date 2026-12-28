package com.example.project_management_backend.feature.chat.repository;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.chat.dto.ChatResponse;
import com.example.project_management_backend.feature.chat.dto.ChatUnreadResponse;
import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.live.service.LivePresence;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** The chats of a user with the last message and the unread count, however many there are, with one query. */
@Repository
@RequiredArgsConstructor
public class ChatListRepository {

    /** Unread messages are only looked for among this many, so a chat nobody opened for a year stays fast. */
    private static final int MOST_UNREAD = 100;
    private static final int PREVIEW_LENGTH = 200;

    /**
     * In the list, a direct chat appears with its first message and the room of an archived project is left out. By its
     * id (:roomId) each of them can be opened, and by those with access to every project (:all) every project room.
     */
    private static final String MINE = """
            with mine as (
                select r.id, r.type, coalesce(r.name, pu.full_name) as title, null::bigint as project_id,
                    pu.id as partner_id, pu.full_name as partner_name,
                    case when pr.level > 1 then pu.username end as partner_username,
                    c.admin, r.type = 'GROUP' or (pu.active and pr.active) as can_write,
                    c.from_id, greatest(c.last_read_id, c.from_id) as read_id, null::timestamptz as since,
                    r.last_message_id, coalesce(r.last_message_at, r.created_at) as at
                from chat_members c join chat_rooms r on r.id = c.room_id
                left join chat_members pc on r.type = 'DIRECT' and pc.room_id = r.id and pc.user_id <> c.user_id
                left join users pu on pu.id = pc.user_id left join roles pr on pr.id = pu.role_id
                where c.user_id = :me and r.type <> 'PROJECT'
                    and (r.id = :roomId or :roomId = 0 and (r.type = 'GROUP' or r.last_message_id > 0))
                union all
                select r.id, r.type, p.name, p.id, null, null, null, false,
                    not p.archived and (:all or p.owner_id = :me or t.member_role <> 'VIEWER'),
                    0, coalesce(c.last_read_id, 0),
                    case when c.room_id is null and p.owner_id <> :me then t.added_at end,
                    r.last_message_id, coalesce(r.last_message_at, r.created_at)
                from projects p join chat_rooms r on r.project_id = p.id
                left join project_members t on t.project_id = p.id and t.user_id = :me
                left join chat_members c on c.room_id = r.id and c.user_id = :me
                where :projects and (r.id = :roomId and (:all or p.owner_id = :me or t.id is not null)
                    or :roomId = 0 and not p.archived and (p.owner_id = :me or t.id is not null)))
            """;

    /** Own messages, deleted ones and those from before joining the project do not count. */
    private static final String UNREAD = """
            (select count(*) from (select m.id, m.author_id, m.deleted_at, m.created_at from chat_messages m
                 where m.room_id = x.id and m.id > x.read_id order by m.id desc limit %d) u
             where u.author_id <> :me and u.deleted_at is null and (x.since is null or u.created_at >= x.since)
                 and not exists (select 1 from chat_hidden_messages h where h.message_id = u.id and h.user_id = :me))
            """.formatted(MOST_UNREAD);

    private static final String FOUND = "from mine where (:type = '' or type = :type) "
            + "and lower(title) like :pattern escape '!' ";

    private final NamedParameterJdbcTemplate jdbc;

    /** @param type null for all */
    public PageResponse<ChatResponse> find(Actor actor, ChatType type, ListQuery query) {
        MapSqlParameterSource params = params(actor, 0).addValue("type", type == null ? "" : type.name())
                .addValue("pattern", query.pattern()).addValue("size", query.size())
                .addValue("offset", (long) query.page() * query.size());
        List<ChatResponse> items = chats("select * " + FOUND + "order by at desc, id desc limit :size offset :offset",
                params);
        long total = query.page() == 0 && items.size() < query.size() ? items.size()
                : jdbc.queryForObject(MINE + "select count(*) " + FOUND, params, Long.class);
        return new PageResponse<>(items, query.page(), query.size(), total,
                (int) ((total + query.size() - 1) / query.size()));
    }

    /** @return empty when the user has no access */
    public Optional<ChatResponse> findOne(Actor actor, Long roomId) {
        return chats("select * from mine", params(actor, roomId)).stream().findFirst();
    }

    public ChatUnreadResponse countUnread(Actor actor) {
        return jdbc.queryForObject(MINE + "select count(*) filter (where n > 0), coalesce(sum(n), 0) from (select "
                + UNREAD + " as n from mine x where x.last_message_id > x.read_id) counted", params(actor, 0),
                (rs, i) -> new ChatUnreadResponse(rs.getLong(1), rs.getLong(2)));
    }

    private static MapSqlParameterSource params(Actor actor, long roomId) {
        return new MapSqlParameterSource("me", actor.userId()).addValue("roomId", roomId)
                .addValue("all", ProjectAccess.canAccessAll(actor))
                .addValue("projects", actor.permissions().contains(PermissionCode.PROJECT_VIEW));
    }

    /** @param page picks the chats; only for these the messages are looked up */
    private List<ChatResponse> chats(String page, MapSqlParameterSource params) {
        return jdbc.query(MINE + "select x.*, " + LivePresence.ONLINE + " as online, p.last_seen_at, " + UNREAD
                + " as unread, l.id as last_id, l.author_id, l.full_name, l.username, left(l.text, " + PREVIEW_LENGTH
                + ") as last_text, l.deleted_at, l.created_at from (" + page + ") x "
                // Nobody is told when the administrator is there
                + "left join user_presence p on p.user_id = x.partner_id and x.partner_username is not null "
                + "left join lateral (select m.id, m.author_id, m.text, m.deleted_at, m.created_at, a.full_name, "
                + "case when ar.level > 1 then a.username end as username from chat_messages m "
                + "join users a on a.id = m.author_id join roles ar on ar.id = a.role_id "
                + "where m.room_id = x.id and m.id > x.from_id and not exists (select 1 from chat_hidden_messages h "
                + "where h.message_id = m.id and h.user_id = :me) order by m.id desc limit 1) l on true "
                + "order by x.at desc, x.id desc", params, (rs, i) -> chat(rs));
    }

    private static ChatResponse chat(ResultSet rs) throws SQLException {
        Long partnerId = rs.getObject("partner_id", Long.class);
        Long lastId = rs.getObject("last_id", Long.class);
        return new ChatResponse(rs.getLong("id"), ChatType.valueOf(rs.getString("type")), rs.getString("title"),
                partnerId == null ? null
                        : new UserSummary(partnerId, rs.getString("partner_name"), rs.getString("partner_username")),
                rs.getBoolean("online"), instant(rs, "last_seen_at"), rs.getObject("project_id", Long.class),
                rs.getBoolean("admin"), rs.getBoolean("can_write"), rs.getInt("unread"),
                lastId == null ? null : new ChatResponse.LastMessage(lastId,
                        new UserSummary(rs.getLong("author_id"), rs.getString("full_name"), rs.getString("username")),
                        rs.getString("last_text"), rs.getTimestamp("deleted_at") != null, instant(rs, "created_at")));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp time = rs.getTimestamp(column);
        return time == null ? null : time.toInstant();
    }
}
