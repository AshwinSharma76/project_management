package com.example.project_management_backend.feature.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.project_management_backend.common.mail.MailService;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.auth.entity.RefreshToken;
import com.example.project_management_backend.feature.auth.repository.RefreshTokenRepository;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the local PostgreSQL database; every test is rolled back. The actor is a level 2 admin. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser
class UserApiTest {

    private static final Set<String> ALL = Set.of("USER_VIEW", "USER_CREATE", "USER_UPDATE", "USER_STATUS");
    private static final String OLD_PASSWORD = "Old@12345";
    private static final String NEW_PASSWORD = "New@12345";

    @MockitoBean MailService mail; // not set up, whatever the properties say
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired PasswordEncoder passwordEncoder;
    @MockitoBean CurrentActorProvider actorProvider;

    Role adminRole;
    Role lowRole;
    Role inactiveRole;
    User self;
    User peer;
    User low;

    @BeforeEach
    void setUp() {
        adminRole = roles.saveAndFlush(new Role("Test Admin Role", null, 2));
        lowRole = roles.saveAndFlush(new Role("Test Low Role", null, 3));
        inactiveRole = new Role("Test Inactive Role", null, 4);
        inactiveRole.setActive(false);
        roles.saveAndFlush(inactiveRole);
        String hash = passwordEncoder.encode(OLD_PASSWORD);
        self = users.saveAndFlush(new User("Zz Self", "zz.self", "zz.self@example.com", hash, adminRole));
        peer = users.saveAndFlush(new User("Zz Peer", "zz.peer", "zz.peer@example.com", hash, adminRole));
        low = users.saveAndFlush(new User("Zz Low", "zz_low", "zz.low@example.com", hash, lowRole));
        actWith(ALL);
    }

    private void actWith(Set<String> permissions) {
        when(actorProvider.current()).thenReturn(new Actor(self.getId(), 2, permissions));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private Map<String, Object> newUser() {
        return new HashMap<>(Map.of("fullName", " Zz New ", "username", "zz.new", "email", "zz.new@example.com",
                "password", NEW_PASSWORD, "roleId", lowRole.getId()));
    }

    private static Map<String, Object> profile(String username, String email) {
        return Map.of("fullName", "Zz Changed", "username", username, "email", email);
    }

    private String url(User user) {
        return "/api/v1/users/" + user.getId();
    }

    private RefreshToken session(User user) {
        return refreshTokens.saveAndFlush(new RefreshToken(user, "hash-" + user.getId(), Instant.now().plusSeconds(600)));
    }

    private boolean isRevoked(RefreshToken token) {
        return refreshTokens.findById(token.getId()).orElseThrow().isRevoked();
    }

    @Test
    void createsUserWithHashedPasswordThatIsNeverReturned() throws Exception {
        send(post("/api/v1/users"), newUser())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fullName").value("Zz New"))
                .andExpect(jsonPath("$.data.role.name").value("Test Low Role"))
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(content().string(not(containsString("assword"))))
                .andExpect(content().string(not(containsString("$2a$"))));

        String hash = users.findByUsernameOrEmail("zz.new").orElseThrow().getPasswordHash();
        assertThat(hash).isNotEqualTo(NEW_PASSWORD);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, hash)).isTrue();
    }

    @Test
    void cannotCreateUserWithForbiddenInactiveOrUnknownRole() throws Exception {
        Map<String, Object> body = newUser();
        body.put("roleId", adminRole.getId());
        send(post("/api/v1/users"), body).andExpect(status().isForbidden());
        body.put("roleId", inactiveRole.getId());
        send(post("/api/v1/users"), body).andExpect(status().isConflict());
        body.put("roleId", -1);
        send(post("/api/v1/users"), body).andExpect(status().isNotFound());
        assertThat(users.findByUsernameOrEmail("zz.new")).isEmpty();
    }

    /** The third row would let one login name match two accounts. */
    @ParameterizedTest
    @CsvSource({
        "ZZ_LOW, free@example.com, Username",
        "zz.free, ZZ.LOW@example.com, Email",
        "zz.low@example.com, free@example.com, Username"})
    void loginNamesMustBeUnique(String username, String email, String field) throws Exception {
        Map<String, Object> body = newUser();
        body.put("username", username);
        body.put("email", email);
        send(post("/api/v1/users"), body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(field + " is already in use"));
    }

    @Test
    void reportsEveryInvalidField() throws Exception {
        send(post("/api/v1/users"), Map.of("username", "a b", "email", "nope", "password", "short"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.roleId").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Short1", "onlyletters", "1234567890",
        "é1ééééééééééééééééééééééééééééééééééééé"}) // 77 bytes: over BCrypt's limit although only 39 characters
    void rejectsWeakPasswords(String password) throws Exception {
        send(patch(url(low) + "/password"), Map.of("newPassword", password)).andExpect(status().isBadRequest());
    }

    @Test
    void listsOnlyUsersBelowOwnLevel() throws Exception {
        mvc.perform(get("/api/v1/users").param("search", "zz "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].username", contains("zz_low")))
                .andExpect(jsonPath("$.data.totalItems").value(1));
        mvc.perform(get("/api/v1/users").param("size", "100"))
                .andExpect(jsonPath("$.data.items[*].role.level", everyItem(greaterThan(2))));
    }

    @Test
    void searchTreatsWildcardsAsText() throws Exception {
        users.saveAndFlush(new User("Zz Other", "zzxlow", "zzx@example.com", "x", lowRole));
        mvc.perform(get("/api/v1/users").param("search", "ZZ_LOW"))
                .andExpect(jsonPath("$.data.items[*].username", contains("zz_low")));
        mvc.perform(get("/api/v1/users").param("search", "zz%"))
                .andExpect(jsonPath("$.data.items", hasSize(0)));
    }

    @Test
    void filtersAndPages() throws Exception {
        for (int i = 1; i <= 3; i++) {
            User user = new User("Zz Page " + i, "zz.page" + i, "zz.page" + i + "@example.com", "x", lowRole);
            user.setActive(i != 3);
            users.saveAndFlush(user);
        }
        String role = lowRole.getId().toString();
        mvc.perform(get("/api/v1/users").param("roleId", role).param("page", "1").param("size", "3"))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.totalItems").value(4))
                .andExpect(jsonPath("$.data.totalPages").value(2));
        mvc.perform(get("/api/v1/users").param("roleId", role).param("active", "false"))
                .andExpect(jsonPath("$.data.items[*].username", contains("zz.page3")));
        mvc.perform(get("/api/v1/users").param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/users").param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/users").param("page", "2147483647")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/users").param("page", "1000000").param("size", "100")).andExpect(status().isOk());
    }

    @Test
    void updatesProfileAndMayKeepOwnNames() throws Exception {
        send(put(url(low)), profile("zz_low", "zz.changed@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Zz Changed"))
                .andExpect(jsonPath("$.data.email").value("zz.changed@example.com"));
        send(put(url(low)), profile("zz.peer", "zz.changed@example.com")).andExpect(status().isConflict());
    }

    @Test
    void changesRoleOnlyToActiveRoleBelowOwnLevel() throws Exception {
        Role other = roles.saveAndFlush(new Role("Test Other Role", null, 5));
        send(patch(url(low) + "/role"), Map.of("roleId", other.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role.level").value(5));
        send(patch(url(low) + "/role"), Map.of("roleId", adminRole.getId())).andExpect(status().isForbidden());
        send(patch(url(low) + "/role"), Map.of("roleId", inactiveRole.getId())).andExpect(status().isConflict());
    }

    @Test
    void deactivatingEndsSessions() throws Exception {
        RefreshToken session = session(low);
        send(patch(url(low) + "/status"), Map.of("active", false))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(false));
        assertThat(isRevoked(session)).isTrue();
        send(patch(url(low) + "/status"), Map.of("active", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(true));
    }

    @Test
    void resetPasswordReplacesItAndEndsSessions() throws Exception {
        RefreshToken session = session(low);
        send(patch(url(low) + "/password"), Map.of("newPassword", NEW_PASSWORD)).andExpect(status().isOk());
        String hash = users.findById(low.getId()).orElseThrow().getPasswordHash();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, hash)).isTrue();
        assertThat(isRevoked(session)).isTrue();
    }

    @Test
    void changesOwnPasswordOnlyWithTheCurrentOne() throws Exception {
        actWith(Set.of());
        RefreshToken session = session(self);
        send(patch("/api/v1/users/me/password"), Map.of("currentPassword", "wrong", "newPassword", NEW_PASSWORD))
                .andExpect(status().isBadRequest());
        assertThat(isRevoked(session)).isFalse();
        send(patch("/api/v1/users/me/password"), Map.of("currentPassword", OLD_PASSWORD, "newPassword", NEW_PASSWORD))
                .andExpect(status().isOk());
        String hash = users.findById(self.getId()).orElseThrow().getPasswordHash();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, hash)).isTrue();
        assertThat(isRevoked(session)).isTrue();
    }

    @Test
    void ownAccountAndPeersAreOffLimits() throws Exception {
        for (User target : new User[] {self, peer}) {
            mvc.perform(get(url(target))).andExpect(status().isForbidden());
            send(put(url(target)), profile("zz.x", "zz.x@example.com")).andExpect(status().isForbidden());
            send(patch(url(target) + "/role"), Map.of("roleId", lowRole.getId())).andExpect(status().isForbidden());
            send(patch(url(target) + "/status"), Map.of("active", false)).andExpect(status().isForbidden());
            send(patch(url(target) + "/password"), Map.of("newPassword", NEW_PASSWORD)).andExpect(status().isForbidden());
        }
    }

    @Test
    void everyActionNeedsItsPermission() throws Exception {
        actWith(Set.of("USER_CREATE", "USER_UPDATE", "USER_STATUS"));
        mvc.perform(get("/api/v1/users")).andExpect(status().isForbidden());
        mvc.perform(get(url(low))).andExpect(status().isForbidden());
        actWith(Set.of("USER_VIEW", "USER_UPDATE", "USER_STATUS"));
        send(post("/api/v1/users"), newUser()).andExpect(status().isForbidden());
        actWith(Set.of("USER_VIEW", "USER_CREATE", "USER_STATUS"));
        send(put(url(low)), profile("zz.x", "zz.x@example.com")).andExpect(status().isForbidden());
        send(patch(url(low) + "/role"), Map.of("roleId", lowRole.getId())).andExpect(status().isForbidden());
        send(patch(url(low) + "/password"), Map.of("newPassword", NEW_PASSWORD)).andExpect(status().isForbidden());
        actWith(Set.of("USER_VIEW", "USER_CREATE", "USER_UPDATE"));
        send(patch(url(low) + "/status"), Map.of("active", false)).andExpect(status().isForbidden());
    }

    @Test
    void unknownUserIsNotFound() throws Exception {
        mvc.perform(get("/api/v1/users/-1")).andExpect(status().isNotFound());
    }
}
