package com.example.project_management_backend.feature.live.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.project_management_backend.common.security.JwtService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Iterator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.transaction.support.TransactionTemplate;

/** A real stream over HTTP. Only sends notifications and changes nothing in the database. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LiveStreamTest {

    @LocalServerPort int port;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;
    @Autowired LiveEventPublisher publisher;
    @Autowired TransactionTemplate transaction;
    @Value("${app.super-admin.username}") String username;

    private HttpResponse<Stream<String>> open(String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/live"))
                .header("Authorization", "Bearer " + token).header("Accept", "text/event-stream").build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofLines());
    }

    /** The next line that starts like this; fails instead of waiting for ever. */
    private static String next(Iterator<String> lines, String start) throws Exception {
        return CompletableFuture.supplyAsync(() -> {
            String line = lines.next();
            while (!line.startsWith(start)) {
                line = lines.next();
            }
            return line;
        }).get(15, TimeUnit.SECONDS);
    }

    @Test
    void sendsCommittedChangesAtOnce() throws Exception {
        String token = jwt.createAccessToken(users.findByUsernameOrEmail(username).orElseThrow().getId());
        HttpResponse<Stream<String>> response = open(token);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("text/event-stream"));
        try (Stream<String> body = response.body()) {
            Iterator<String> lines = body.iterator();
            assertThat(next(lines, "event:")).isEqualTo("event:ready");
            transaction.executeWithoutResult(t -> {
                publisher.publish(LiveEvent.of(LiveResource.TASK, -1L).toEveryone());
                t.setRollbackOnly();
            });
            transaction.executeWithoutResult(
                    t -> publisher.publish(LiveEvent.of(LiveResource.HOLIDAY, -2L).toEveryone()));
            // The change that was rolled back never arrives
            assertThat(next(lines, "event:")).isEqualTo("event:change");
            assertThat(next(lines, "data:"))
                    .isEqualTo("data:{\"resource\":\"HOLIDAY\",\"id\":-2,\"projectId\":null}");
        }
    }

    @Test
    void needsALogin() throws Exception {
        HttpResponse<Stream<String>> response = open("garbage");
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body().collect(Collectors.joining())).contains("\"message\":\"Please log in\"");
    }
}
