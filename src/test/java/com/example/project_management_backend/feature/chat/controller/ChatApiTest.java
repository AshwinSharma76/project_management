package com.example.project_management_backend.feature.chat.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.chat.repository.ChatMemberRepository;
import com.example.project_management_backend.feature.live.service.LivePresence;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class ChatApiTest {

    private static final String[] TEAM = {"PROJECT_VIEW"};
    private static final String[] OWNER = {"PROJECT_VIEW", "PROJECT_CREATE", "PROJECT_MEMBER_MANAGE",
        "PROJECT_UPDATE"};
    private static final String[] BOSS = {"PROJECT_VIEW", "PROJECT_VIEW_ALL", "USER_VIEW", "USER_UPDATE"};

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;
    @Autowired LivePresence presence;
    @Autowired ChatMemberRepository chatMembers;
    @MockitoBean CurrentActorProvider actorProvider;

    User boss;
    User ravi;
    User meera;
    User zoya;

    @BeforeEach
    void setUp() {
        boss = user("boss", roles.saveAndFlush(new Role("Test Chat High", null, 30)));
        Role low = roles.saveAndFlush(new Role("Test Chat Low", null, 40));
        ravi = user("ravi", low);
        meera = user("meera", low);
        zoya = user("zoya", low);
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }

    /** @param body fields and values, one after the other */
    private ResultActions send(User user, String[] permissions, String method, String path, Object... body)
            throws Exception {
        entityManager.flush();
        entityManager.clear();
        when(actorProvider.current())
                .thenReturn(new Actor(user.getId(), user.getRole().getLevel(), Set.of(permissions)));
        Map<String, Object> fields = new HashMap<>();
        for (int i = 0; i < body.length; i += 2) {
            fields.put((String) body[i], body[i + 1]);
        }
        return mvc.perform(request(HttpMethod.valueOf(method), "/api/v1" + path)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(fields)));
    }

    private ResultActions as(User user, String method, String path, Object... body) throws Exception {
        return send(user, TEAM, method, path, body);
    }

    private long id(ResultActions result) throws Exception {
        return json.readTree(result.andExpect(status().is2xxSuccessful()).andReturn().getResponse()
                .getContentAsString()).at("/data/id").asLong();
    }

    private long direct(User from, User to) throws Exception {
        return id(as(from, "POST", "/chats/direct", "userId", to.getId()));
    }

    private long write(User user, long chat, String text) throws Exception {
        return id(as(user, "POST", "/chats/" + chat + "/messages", "text", text));
    }

    private long group(User creator, User... others) throws Exception {
        return id(as(creator, "POST", "/chats/groups", "name", " Zq Lunch ",
                "userIds", List.of(others).stream().map(User::getId).toList()));
    }

    private ResultActions messages(User user, long chat, String query) throws Exception {
        return as(user, "GET", "/chats/" + chat + "/messages" + query);
    }

    private void expectUnread(User user, int chats, int messages) throws Exception {
        as(user, "GET", "/chats/unread-count").andExpect(jsonPath("$.data.chats").value(chats))
                .andExpect(jsonPath("$.data.messages").value(messages));
    }

    @Test
    void twoPeopleHaveOneChatThatNobodyElseCanSee() throws Exception {
        long chat = direct(ravi, meera);
        as(meera, "GET", "/chats").andExpect(jsonPath("$.data.totalItems").value(0)); // nothing written yet
        long message = write(ravi, chat, "  Hi Meera \n");
        assertThat(direct(meera, ravi)).isEqualTo(chat);
        as(meera, "GET", "/chats?type=DIRECT&search=RAVI").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("Zq ravi"))
                .andExpect(jsonPath("$.data.items[0].partner.id").value(ravi.getId()))
                .andExpect(jsonPath("$.data.items[0].unreadCount").value(1))
                .andExpect(jsonPath("$.data.items[0].canWrite").value(true))
                .andExpect(jsonPath("$.data.items[0].lastMessage.text").value("Hi Meera"));
        as(ravi, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.unreadCount").value(0))
                .andExpect(jsonPath("$.data.name").value("Zq meera"));
        expectUnread(meera, 1, 1);
        as(meera, "PATCH", "/chats/" + chat + "/read", "messageId", message).andExpect(status().isOk());
        expectUnread(meera, 0, 0);

        // Whatever permissions somebody has
        for (String path : List.of("/chats/" + chat, "/chats/" + chat + "/messages", "/chats/" + chat + "/members",
                "/chat-messages/" + message)) {
            send(boss, BOSS, "GET", path).andExpect(status().isNotFound());
        }
        send(boss, BOSS, "POST", "/chats/" + chat + "/messages", "text", "x").andExpect(status().isNotFound());
        send(boss, BOSS, "DELETE", "/chat-messages/" + message + "?for=EVERYONE").andExpect(status().isNotFound());
        send(boss, BOSS, "PATCH", "/chats/" + chat + "/read", "messageId", message).andExpect(status().isNotFound());
        send(boss, BOSS, "GET", "/chats").andExpect(jsonPath("$.data.totalItems").value(0));
    }

    @Test
    void directChatsNeedAnotherActivePerson() throws Exception {
        as(ravi, "POST", "/chats/direct", "userId", ravi.getId()).andExpect(status().isBadRequest());
        as(ravi, "POST", "/chats/direct", "userId", -1).andExpect(status().isNotFound());
        as(ravi, "POST", "/chats/direct").andExpect(status().isBadRequest());
        Long admin = jdbc.queryForObject("select min(u.id) from users u join roles r on r.id = u.role_id "
                + "where r.level = 1", Long.class);
        as(ravi, "POST", "/chats/direct", "userId", admin).andExpect(status().isNotFound());
        long chat = direct(ravi, meera);
        write(meera, chat, "Bye");
        meera.setActive(false);
        users.saveAndFlush(meera);
        as(ravi, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.canWrite").value(false));
        as(ravi, "POST", "/chats/" + chat + "/messages", "text", "x").andExpect(status().isConflict());
        messages(ravi, chat, "").andExpect(jsonPath("$.data.items", hasSize(1)));
        as(ravi, "POST", "/chats/direct", "userId", meera.getId()).andExpect(status().isOk()); // the old one
        as(zoya, "POST", "/chats/direct", "userId", meera.getId()).andExpect(status().isNotFound());
    }

    @Test
    void messagesComeInPortions() throws Exception {
        long chat = direct(ravi, meera);
        for (int i = 1; i <= 7; i++) {
            write(ravi, chat, "m" + i);
        }
        messages(meera, chat, "?limit=3").andExpect(jsonPath("$.data.items[*].text", contains("m5", "m6", "m7")))
                .andExpect(jsonPath("$.data.hasMore").value(true));
        long fifth = jdbc.queryForObject("select id from chat_messages where text = 'm5' and room_id = ?",
                Long.class, chat);
        messages(meera, chat, "?limit=4&before=" + fifth)
                .andExpect(jsonPath("$.data.items[*].text", contains("m1", "m2", "m3", "m4")))
                .andExpect(jsonPath("$.data.hasMore").value(false));
        messages(meera, chat, "?limit=1&after=" + fifth).andExpect(jsonPath("$.data.items[*].text", contains("m6")))
                .andExpect(jsonPath("$.data.hasMore").value(true));
        messages(meera, chat, "?after=" + (fifth + 2)).andExpect(jsonPath("$.data.items", hasSize(0)));
        for (String wrong : List.of("?limit=0", "?limit=101", "?before=x", "?before=5&after=4")) {
            messages(meera, chat, wrong).andExpect(status().isBadRequest());
        }
    }

    private long mention(User user, long chat, String text, boolean all, User... people) throws Exception {
        return id(as(user, "POST", "/chats/" + chat + "/messages", "text", text, "mentionAll", all,
                "mentionedUserIds", List.of(people).stream().map(User::getId).toList()));
    }

    private void expectBell(User user, int count) throws Exception {
        as(user, "GET", "/notifications/unread-count").andExpect(jsonPath("$.data.count").value(count));
        as(user, "GET", "/notifications?type=CHAT_MENTION").andExpect(jsonPath("$.data.totalItems").value(count));
    }

    @Test
    void mentionedPeopleAreToldUntilTheyRead() throws Exception {
        long chat = group(ravi, meera, zoya);
        long message = mention(ravi, chat, "@Zq meera please look", false, meera, ravi);
        expectBell(meera, 1);
        expectBell(zoya, 0);
        expectBell(ravi, 0); // not about yourself
        as(meera, "GET", "/notifications?search=lunch")
                .andExpect(jsonPath("$.data.items[0].type").value("CHAT_MENTION"))
                .andExpect(jsonPath("$.data.items[0].actor.id").value(ravi.getId()))
                .andExpect(jsonPath("$.data.items[0].chat.id").value(chat))
                .andExpect(jsonPath("$.data.items[0].chat.name").value("Zq Lunch"))
                .andExpect(jsonPath("$.data.items[0].chat.messageId").value(message))
                .andExpect(jsonPath("$.data.items[0].chat.text").value("@Zq meera please look"))
                .andExpect(jsonPath("$.data.items[0].task").isEmpty());
        messages(zoya, chat, "").andExpect(jsonPath("$.data.items[0].mentions[*].fullName",
                contains("Zq ravi", "Zq meera"))).andExpect(jsonPath("$.data.items[0].mentionAll").value(false));

        long second = mention(ravi, chat, "@all hello", true);
        expectBell(meera, 2);
        expectBell(zoya, 1);
        expectBell(ravi, 0);
        as(meera, "PATCH", "/chats/" + chat + "/read", "messageId", message).andExpect(status().isOk());
        expectBell(meera, 1);
        as(meera, "PATCH", "/chats/" + chat + "/read", "messageId", second).andExpect(status().isOk());
        expectBell(meera, 0);
        expectBell(zoya, 1);
        write(zoya, chat, "Hi"); // answering is reading
        expectBell(zoya, 0);
    }

    @Test
    void onlyPeopleOfTheChatCanBeMentioned() throws Exception {
        long chat = group(ravi, meera);
        for (Object wrong : List.of(List.of(zoya.getId()), List.of(-3), List.of(meera.getId(), zoya.getId()))) {
            as(ravi, "POST", "/chats/" + chat + "/messages", "text", "x", "mentionedUserIds", wrong)
                    .andExpect(status().isConflict());
        }
        as(ravi, "POST", "/chats/" + chat + "/messages", "text", "x", "mentionedUserIds",
                LongStream.range(1, 22).boxed().toList()).andExpect(status().isBadRequest());
        long direct = direct(ravi, meera);
        mention(ravi, direct, "@Zq meera", false, meera);
        as(meera, "GET", "/notifications").andExpect(jsonPath("$.data.items[0].chat.type").value("DIRECT"))
                .andExpect(jsonPath("$.data.items[0].chat.name").isEmpty());
        meera.setActive(false);
        users.saveAndFlush(meera);
        as(ravi, "POST", "/chats/" + chat + "/messages", "text", "x", "mentionedUserIds", List.of(meera.getId()))
                .andExpect(status().isConflict());
        mention(ravi, chat, "@all", true);
        assertThat(jdbc.queryForObject("select count(*) from notifications where chat_room_id = ?", Long.class, chat))
                .isZero();
    }

    @Test
    void editingAndDeletingChangesTheMentions() throws Exception {
        long chat = group(ravi, meera, zoya);
        long message = mention(ravi, chat, "@Zq meera", false, meera);
        as(ravi, "PUT", "/chat-messages/" + message, "text", "@Zq zoya", "mentionedUserIds", List.of(zoya.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.mentions[*].id",
                        contains(zoya.getId().intValue())));
        expectBell(meera, 0);
        expectBell(zoya, 1);
        as(ravi, "PUT", "/chat-messages/" + message, "text", "@all @Zq zoya", "mentionAll", true,
                "mentionedUserIds", List.of(zoya.getId())).andExpect(status().isOk());
        expectBell(meera, 1);
        expectBell(zoya, 1); // not twice
        as(ravi, "PUT", "/chat-messages/" + message, "text", "@all again", "mentionAll", true)
                .andExpect(status().isOk());
        expectBell(zoya, 1);
        as(zoya, "DELETE", "/chat-messages/" + message + "?for=ME").andExpect(status().isOk());
        expectBell(zoya, 0);
        as(ravi, "DELETE", "/chats/" + chat + "/members/" + zoya.getId()).andExpect(status().isOk());
        as(ravi, "DELETE", "/chat-messages/" + message + "?for=EVERYONE").andExpect(status().isOk());
        expectBell(meera, 0);
        as(meera, "GET", "/chat-messages/" + message).andExpect(jsonPath("$.data.mentionAll").value(false))
                .andExpect(jsonPath("$.data.mentions", hasSize(0)));
    }

    @Test
    void notificationsEndWithTheAccess() throws Exception {
        long chat = group(ravi, meera, zoya);
        mention(ravi, chat, "@all", true);
        as(ravi, "DELETE", "/chats/" + chat + "/members/" + zoya.getId()).andExpect(status().isOk());
        expectBell(zoya, 0);
        // Everybody who leaves at last takes the group and its notifications along
        as(ravi, "DELETE", "/chats/" + chat + "/members/" + ravi.getId()).andExpect(status().isOk());
        expectBell(meera, 1);
        as(meera, "DELETE", "/chats/" + chat + "/members/" + meera.getId()).andExpect(status().isOk());
        expectBell(meera, 0);

        long project = id(send(ravi, OWNER, "POST", "/projects", "name", "Zq App"));
        jdbc.update("insert into project_members (project_id, user_id) values (?, ?)", project, meera.getId());
        long room = id(as(meera, "GET", "/projects/" + project + "/chat"));
        mention(meera, room, "@all", true);
        expectBell(ravi, 1);
        as(ravi, "GET", "/notifications?search=zq app")
                .andExpect(jsonPath("$.data.items[0].chat.name").value("Zq App"));
        mention(ravi, room, "@Zq meera", false, meera);
        expectBell(ravi, 0);
        expectBell(meera, 1);
        as(ravi, "POST", "/chats/" + room + "/messages", "text", "x", "mentionedUserIds", List.of(zoya.getId()))
                .andExpect(status().isConflict());
        entityManager.flush();
        jdbc.update("delete from project_members where project_id = ? and user_id = ?", project, meera.getId());
        expectBell(meera, 0);
    }

    @Test
    void mentionsCanBeTurnedOff() throws Exception {
        long chat = group(ravi, meera);
        as(meera, "PUT", "/notifications/preferences", "preferences",
                List.of(Map.of("type", "CHAT_MENTION", "inApp", false, "email", false))).andExpect(status().isOk());
        mention(ravi, chat, "@all", true, meera);
        expectBell(meera, 0);
        messages(meera, chat, "").andExpect(jsonPath("$.data.items[0].mentionAll").value(true));
    }

    @Test
    void textIsChecked() throws Exception {
        long chat = direct(ravi, meera);
        for (String wrong : List.of("", "  \n ", "x".repeat(4001))) {
            as(ravi, "POST", "/chats/" + chat + "/messages", "text", wrong).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.text").exists());
        }
        write(ravi, chat, "😀".repeat(300) + "x".repeat(3000));
        as(meera, "GET", "/chats/" + chat).andExpect(status().isOk());
    }

    @Test
    void answersQuoteTheMessage() throws Exception {
        long chat = direct(ravi, meera);
        long first = write(ravi, chat, "Lunch? " + "x".repeat(300));
        long answer = id(as(meera, "POST", "/chats/" + chat + "/messages", "text", "Yes", "replyToId", first));
        as(ravi, "GET", "/chat-messages/" + answer).andExpect(jsonPath("$.data.replyTo.id").value(first))
                .andExpect(jsonPath("$.data.replyTo.author.id").value(ravi.getId()))
                .andExpect(jsonPath("$.data.replyTo.text").value("Lunch? " + "x".repeat(193)));
        as(ravi, "DELETE", "/chat-messages/" + first + "?for=EVERYONE").andExpect(status().isOk());
        as(meera, "GET", "/chat-messages/" + answer).andExpect(jsonPath("$.data.text").value("Yes"))
                .andExpect(jsonPath("$.data.replyTo.text").isEmpty())
                .andExpect(jsonPath("$.data.replyTo.deleted").value(true));
        as(meera, "POST", "/chats/" + chat + "/messages", "text", "x", "replyToId", first)
                .andExpect(status().isConflict());
        long other = direct(ravi, zoya);
        as(ravi, "POST", "/chats/" + other + "/messages", "text", "x", "replyToId", answer)
                .andExpect(status().isNotFound());
    }

    @Test
    void onlyTheAuthorEdits() throws Exception {
        long chat = direct(ravi, meera);
        long message = write(ravi, chat, "Helo");
        as(meera, "PUT", "/chat-messages/" + message, "text", "x").andExpect(status().isForbidden());
        as(ravi, "PUT", "/chat-messages/" + message, "text", "Helo").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.editedAt").isEmpty());
        as(ravi, "PUT", "/chat-messages/" + message, "text", "Hello").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.text").value("Hello")).andExpect(jsonPath("$.data.editedAt").isNotEmpty());
        as(meera, "GET", "/chat-messages/" + message).andExpect(jsonPath("$.data.canEdit").value(false))
                .andExpect(jsonPath("$.data.canDeleteForEveryone").value(false));
        as(ravi, "DELETE", "/chat-messages/" + message + "?for=EVERYONE").andExpect(status().isOk());
        as(ravi, "PUT", "/chat-messages/" + message, "text", "x").andExpect(status().isConflict());
        as(ravi, "PUT", "/chat-messages/-5", "text", "x").andExpect(status().isNotFound());
    }

    @Test
    void deletingForMeChangesNothingForTheOther() throws Exception {
        long chat = direct(ravi, meera);
        long kept = write(ravi, chat, "kept");
        long message = write(ravi, chat, "wrong");
        expectUnread(meera, 1, 2);
        as(meera, "DELETE", "/chat-messages/" + message + "?for=ME").andExpect(status().isOk());
        as(meera, "DELETE", "/chat-messages/" + message + "?for=ME").andExpect(status().isNotFound());
        as(meera, "GET", "/chat-messages/" + message).andExpect(status().isNotFound());
        messages(meera, chat, "").andExpect(jsonPath("$.data.items[*].text", contains("kept")));
        as(meera, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.lastMessage.id").value(kept));
        expectUnread(meera, 1, 1);
        messages(ravi, chat, "").andExpect(jsonPath("$.data.items[*].text", contains("kept", "wrong")));
    }

    @Test
    void deletingForEveryoneRemovesTheTextWithinAnHour() throws Exception {
        long chat = direct(ravi, meera);
        long message = write(ravi, chat, "secret");
        as(meera, "DELETE", "/chat-messages/" + message + "?for=EVERYONE").andExpect(status().isForbidden());
        for (String wrong : List.of("", "?for=ALL")) {
            as(ravi, "DELETE", "/chat-messages/" + message + wrong).andExpect(status().isBadRequest());
        }
        as(ravi, "DELETE", "/chat-messages/" + message + "?for=EVERYONE").andExpect(status().isOk());
        as(ravi, "DELETE", "/chat-messages/" + message + "?for=EVERYONE").andExpect(status().isOk());
        messages(meera, chat, "").andExpect(jsonPath("$.data.items[0].deleted").value(true))
                .andExpect(jsonPath("$.data.items[0].deletedByOther").value(false))
                .andExpect(jsonPath("$.data.items[0].text").isEmpty());
        expectUnread(meera, 0, 0);
        entityManager.flush();
        assertThat(jdbc.queryForObject("select text from chat_messages where id = ?", String.class, message)).isNull();

        long old = write(ravi, chat, "old");
        entityManager.flush();
        jdbc.update("update chat_messages set created_at = now() - interval '61 minutes' where id = ?", old);
        as(ravi, "GET", "/chat-messages/" + old).andExpect(jsonPath("$.data.canDeleteForEveryone").value(false))
                .andExpect(jsonPath("$.data.canEdit").value(true));
        as(ravi, "DELETE", "/chat-messages/" + old + "?for=EVERYONE").andExpect(status().isConflict());
        as(ravi, "DELETE", "/chat-messages/" + old + "?for=ME").andExpect(status().isOk());
    }

    @Test
    void aGroupIsManagedByItsCreator() throws Exception {
        long chat = group(ravi, meera);
        write(ravi, chat, "before Zoya");
        as(meera, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.name").value("Zq Lunch"))
                .andExpect(jsonPath("$.data.type").value("GROUP"))
                .andExpect(jsonPath("$.data.groupAdmin").value(false));
        as(meera, "PUT", "/chats/" + chat, "name", "x").andExpect(status().isForbidden());
        as(meera, "POST", "/chats/" + chat + "/members", "userIds", List.of(zoya.getId()))
                .andExpect(status().isForbidden());
        as(meera, "DELETE", "/chats/" + chat + "/members/" + ravi.getId()).andExpect(status().isForbidden());
        as(zoya, "GET", "/chats/" + chat).andExpect(status().isNotFound());
        as(ravi, "PUT", "/chats/" + chat, "name", "Dinner").andExpect(jsonPath("$.data.name").value("Dinner"));
        long early = jdbc.queryForObject("select max(id) from chat_messages where room_id = ?", Long.class, chat);
        as(ravi, "POST", "/chats/" + chat + "/members", "userIds", List.of(zoya.getId(), meera.getId()))
                .andExpect(status().isOk());

        // New members see what is written from now on
        messages(zoya, chat, "").andExpect(jsonPath("$.data.items", hasSize(0)));
        as(zoya, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.lastMessage").isEmpty())
                .andExpect(jsonPath("$.data.unreadCount").value(0));
        as(zoya, "GET", "/chat-messages/" + early).andExpect(status().isNotFound());
        as(ravi, "POST", "/chats/" + chat + "/messages", "text", "after", "replyToId", early)
                .andExpect(status().isCreated());
        messages(zoya, chat, "?after=0").andExpect(jsonPath("$.data.items[*].text", contains("after")))
                .andExpect(jsonPath("$.data.items[0].replyTo.text").isEmpty());
        as(meera, "GET", "/chats/" + chat + "/members?search=zq").andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.items[*].admin", contains(false, true, false)));

        as(ravi, "DELETE", "/chats/" + chat + "/members/" + zoya.getId()).andExpect(status().isOk());
        as(zoya, "GET", "/chats/" + chat).andExpect(status().isNotFound());
        as(ravi, "DELETE", "/chats/" + chat + "/members/" + zoya.getId()).andExpect(status().isNotFound());
        as(ravi, "DELETE", "/chats/" + chat + "/members/" + ravi.getId()).andExpect(status().isOk());
        as(meera, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.groupAdmin").value(true));
        as(meera, "DELETE", "/chats/" + chat + "/members/" + meera.getId()).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from chat_messages where room_id = ?", Long.class, chat))
                .isZero();
    }

    @Test
    void groupsNeedPeopleWhoExist() throws Exception {
        for (Object[] wrong : new Object[][] {{"name", " ", "userIds", List.of(meera.getId())},
            {"name", "x", "userIds", List.of()}, {"name", "x", "userIds", List.of(ravi.getId())},
            {"name", "x".repeat(101), "userIds", List.of(meera.getId())}}) {
            as(ravi, "POST", "/chats/groups", wrong).andExpect(status().isBadRequest());
        }
        as(ravi, "POST", "/chats/groups", "name", "x", "userIds", List.of(meera.getId(), -7))
                .andExpect(status().isNotFound());
        long chat = direct(ravi, meera);
        as(ravi, "PUT", "/chats/" + chat, "name", "x").andExpect(status().isConflict());
        as(ravi, "DELETE", "/chats/" + chat + "/members/" + ravi.getId()).andExpect(status().isConflict());
    }

    @Test
    void aGroupIsNeverWithoutAnActiveAdministrator() throws Exception {
        long chat = group(ravi, meera, zoya);
        meera.setActive(false);
        users.saveAndFlush(meera);
        chatMembers.passOnGroups(ravi.getId());
        as(zoya, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.groupAdmin").value(true));
        long second = group(ravi, zoya);
        as(ravi, "DELETE", "/chats/" + second + "/members/" + ravi.getId()).andExpect(status().isOk());
        as(zoya, "GET", "/chats/" + second).andExpect(jsonPath("$.data.groupAdmin").value(true));
    }

    @Test
    void aProjectHasAChatForItsTeam() throws Exception {
        long project = id(send(ravi, OWNER, "POST", "/projects", "name", "Zq App"));
        jdbc.update("insert into project_members (project_id, user_id, member_role) values (?, ?, 'MEMBER'), "
                + "(?, ?, 'VIEWER')", project, meera.getId(), project, zoya.getId());
        as(meera, "GET", "/chats").andExpect(jsonPath("$.data.items[*].name", hasItem("Zq App")));
        long chat = id(as(meera, "GET", "/projects/" + project + "/chat"));
        long message = write(meera, chat, "Done!");
        expectUnread(zoya, 1, 1);
        as(zoya, "PATCH", "/chats/" + chat + "/read", "messageId", message + 1000).andExpect(status().isOk());
        expectUnread(zoya, 0, 0);
        write(ravi, chat, "Great"); // reading ahead was not possible
        expectUnread(zoya, 1, 1);
        as(zoya, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.canWrite").value(false))
                .andExpect(jsonPath("$.data.projectId").value(project));
        as(zoya, "POST", "/chats/" + chat + "/messages", "text", "x").andExpect(status().isConflict());
        as(zoya, "GET", "/chats/" + chat + "/members").andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.items[?(@.admin == true)].user.id", contains(ravi.getId().intValue())));
        as(meera, "PUT", "/chats/" + chat, "name", "x").andExpect(status().isConflict());

        // Others
        as(boss, "GET", "/chats/" + chat).andExpect(status().isNotFound());
        as(boss, "GET", "/chats/" + chat + "/messages").andExpect(status().isForbidden());
        as(boss, "GET", "/projects/" + project + "/chat").andExpect(status().isForbidden());
        send(boss, BOSS, "GET", "/chats").andExpect(jsonPath("$.data.items[*].name", not(hasItem("Zq App"))));
        send(boss, BOSS, "GET", "/projects/" + project + "/chat").andExpect(status().isOk());
        send(meera, new String[0], "GET", "/chats/" + chat + "/messages").andExpect(status().isForbidden());
        send(meera, new String[0], "GET", "/chats").andExpect(jsonPath("$.data.totalItems").value(0));

        // The owner can remove what others wrote, also later
        jdbc.update("update chat_messages set created_at = now() - interval '3 days' where id = ?", message);
        as(ravi, "GET", "/chat-messages/" + message).andExpect(jsonPath("$.data.canDeleteForEveryone").value(true))
                .andExpect(jsonPath("$.data.canEdit").value(false));
        as(ravi, "DELETE", "/chat-messages/" + message + "?for=EVERYONE").andExpect(status().isOk());
        as(meera, "GET", "/chat-messages/" + message).andExpect(jsonPath("$.data.deletedByOther").value(true));

        // Out of the team, out of the chat
        entityManager.flush();
        jdbc.update("delete from project_members where project_id = ? and user_id = ?", project, meera.getId());
        messages(meera, chat, "").andExpect(status().isForbidden());
        jdbc.update("update projects set archived = true where id = ?", project);
        as(ravi, "GET", "/chats").andExpect(jsonPath("$.data.items[*].name", not(hasItem("Zq App"))));
        as(ravi, "GET", "/projects/" + project + "/chat").andExpect(jsonPath("$.data.canWrite").value(false));
        as(ravi, "POST", "/chats/" + chat + "/messages", "text", "x").andExpect(status().isConflict());
    }

    @Test
    void unreadStopsAtAHundredAndStartsWhenJoining() throws Exception {
        long project = id(send(ravi, OWNER, "POST", "/projects", "name", "Zq Busy"));
        long chat = id(as(ravi, "GET", "/projects/" + project + "/chat"));
        entityManager.flush();
        jdbc.update("insert into chat_messages (room_id, author_id, text, created_at) "
                + "select ?, ?, 'm' || g, now() - interval '1 day' from generate_series(1, 150) g",
                chat, ravi.getId());
        jdbc.update("update chat_rooms set last_message_id = (select max(id) from chat_messages where room_id = ?), "
                + "last_message_at = now() where id = ?", chat, chat);
        jdbc.update("insert into project_members (project_id, user_id, added_at) values (?, ?, now()), "
                + "(?, ?, now() - interval '9 days')", project, zoya.getId(), project, meera.getId());
        as(zoya, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.unreadCount").value(0));
        as(meera, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.unreadCount").value(100));
        messages(zoya, chat, "").andExpect(jsonPath("$.data.items", hasSize(30)));
    }

    @Test
    void chatsAreListedByTheirNewestMessage() throws Exception {
        long first = direct(ravi, meera);
        write(ravi, first, "1");
        long second = direct(ravi, zoya);
        write(zoya, second, "2");
        entityManager.flush();
        jdbc.update("update chat_rooms set last_message_at = now() - interval '1 hour' where id = ?", first);
        as(ravi, "GET", "/chats?size=1").andExpect(jsonPath("$.data.items[0].id").value(second))
                .andExpect(jsonPath("$.data.totalItems").value(2)).andExpect(jsonPath("$.data.totalPages").value(2));
        as(ravi, "GET", "/chats?size=1&page=1").andExpect(jsonPath("$.data.items[0].id").value(first));
        as(ravi, "GET", "/chats?size=1&page=9").andExpect(jsonPath("$.data.totalItems").value(2));
        as(ravi, "GET", "/chats?search=%25").andExpect(jsonPath("$.data.totalItems").value(0));
        as(ravi, "GET", "/chats?type=x").andExpect(status().isBadRequest());
    }

    @Test
    void nobodySeesWhenTheAdministratorIsOnline() throws Exception {
        User admin = users.findWithRoleById(jdbc.queryForObject("select min(u.id) from users u join roles r "
                + "on r.id = u.role_id where r.level = 1", Long.class)).orElseThrow();
        long chat = direct(admin, ravi);
        write(admin, chat, "Hello");
        presence.seen(Set.of(admin.getId(), ravi.getId()));
        as(ravi, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.partnerOnline").value(false))
                .andExpect(jsonPath("$.data.partnerLastSeenAt").isEmpty())
                .andExpect(jsonPath("$.data.partner.username").isEmpty());
        as(ravi, "GET", "/chats/" + chat + "/members")
                .andExpect(jsonPath("$.data.items[?(@.online == true)].user.id", contains(ravi.getId().intValue())));
        as(admin, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.partnerOnline").value(true));
        assertThat(chatMembers.findOnlinePartners(Set.of(admin.getId(), ravi.getId())))
                .containsOnlyKeys(ravi.getId());
    }

    @Test
    void showsWhoIsOnline() throws Exception {
        long chat = direct(ravi, meera);
        write(ravi, chat, "x");
        presence.seen(Set.of(meera.getId(), -4L));
        presence.seen(Set.of(meera.getId()));
        as(ravi, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.partnerOnline").value(true));
        as(ravi, "GET", "/chats/users?search=zq").andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.items[?(@.online == true)].id", contains(meera.getId().intValue())));
        jdbc.update("update user_presence set last_seen_at = now() - interval '61 seconds'");
        as(ravi, "GET", "/chats/" + chat).andExpect(jsonPath("$.data.partnerOnline").value(false))
                .andExpect(jsonPath("$.data.partnerLastSeenAt").isNotEmpty());
        presence.findGone();
        as(ravi, "GET", "/chats/presence?userIds=" + meera.getId() + "," + zoya.getId())
                .andExpect(jsonPath("$.data", hasSize(2))).andExpect(jsonPath("$.data[0].online").value(false))
                .andExpect(jsonPath("$.data[1].lastSeenAt").isEmpty());
        as(ravi, "GET", "/chats/presence?userIds=").andExpect(status().isBadRequest());
    }
}
