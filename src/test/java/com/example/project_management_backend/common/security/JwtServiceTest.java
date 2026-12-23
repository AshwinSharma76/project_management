package com.example.project_management_backend.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "test-secret-with-at-least-32-characters";
    private final JwtService service = new JwtService(SECRET, Duration.ofMinutes(15));

    @Test
    void readsBackItsOwnToken() {
        assertThat(service.readUserId(service.createAccessToken(7L))).contains(7L);
    }

    @Test
    void rejectsExpiredToken() {
        String expired = new JwtService(SECRET, Duration.ofSeconds(-1)).createAccessToken(7L);
        assertThat(service.readUserId(expired)).isEmpty();
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        String foreign = new JwtService("another-secret-with-at-least-32-chars", Duration.ofMinutes(15))
                .createAccessToken(7L);
        assertThat(service.readUserId(foreign)).isEmpty();
    }

    @Test
    void rejectsUnsignedAndMalformedTokens() {
        // {"alg":"none"} . {"iss":"project-management","sub":"1"}
        String unsigned = "eyJhbGciOiJub25lIn0.eyJpc3MiOiJwcm9qZWN0LW1hbmFnZW1lbnQiLCJzdWIiOiIxIn0.";
        assertThat(service.readUserId(unsigned)).isEmpty();
        assertThat(service.readUserId("garbage")).isEmpty();
        assertThat(service.readUserId("")).isEmpty();
    }

    @Test
    void refusesShortSecret() {
        assertThatThrownBy(() -> new JwtService("too-short", Duration.ofMinutes(15))).isInstanceOf(RuntimeException.class);
    }
}
