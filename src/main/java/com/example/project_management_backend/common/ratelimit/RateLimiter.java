package com.example.project_management_backend.common.ratelimit;

import com.example.project_management_backend.common.exception.TooManyRequestsException;
import com.example.project_management_backend.common.filter.RequestLoggingFilter;
import com.example.project_management_backend.common.security.JwtService;
import com.example.project_management_backend.common.util.Sha256;
import com.example.project_management_backend.feature.heartbeat.controller.HeartbeatController;
import com.example.project_management_backend.feature.job.controller.JobController;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/**
 * Decides whether a client sends too many requests. Logged-in users are counted one by one, because a whole office can
 * share one internet address. Without a valid token only the address is known.
 */
@Component
public class RateLimiter {

    private static final String BEARER = "Bearer ";
    /** Called by monitoring tools and by the hosting. */
    private static final Set<String> UNLIMITED = Set.of(HeartbeatController.PATH, JobController.PATH);
    /** Where passwords and OTPs can be guessed or emails be caused without logging in. */
    private static final Set<String> SENSITIVE = Set.of("/api/v1/auth/login", "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password");
    /** /chats and /chat-messages */
    private static final String CHAT = "/api/v1/chat";
    private static final Set<String> READING = Set.of("GET", "HEAD", "OPTIONS");

    private final JwtService jwtService;
    private final SharedRateLimit shared;
    private final boolean enabled;
    private final String addressHeader;
    private final int loginPerMinute;
    private final TokenBuckets logins;
    private final TokenBuckets anonymous;
    private final TokenBuckets reads;
    private final TokenBuckets writes;
    private final TokenBuckets chatReads;
    private final TokenBuckets chatWrites;

    public RateLimiter(JwtService jwtService, SharedRateLimit shared,
            @Value("${app.rate-limit.enabled}") boolean enabled,
            @Value("${app.rate-limit.client-address-header}") String addressHeader,
            @Value("${app.rate-limit.login-per-minute}") int loginPerMinute,
            @Value("${app.rate-limit.anonymous-per-minute}") int anonymousPerMinute,
            @Value("${app.rate-limit.read-per-minute}") int readPerMinute,
            @Value("${app.rate-limit.write-per-minute}") int writePerMinute,
            @Value("${app.rate-limit.chat-read-per-minute}") int chatReadPerMinute,
            @Value("${app.rate-limit.chat-write-per-minute}") int chatWritePerMinute) {
        this.jwtService = jwtService;
        this.shared = shared;
        this.enabled = enabled;
        this.addressHeader = addressHeader;
        this.loginPerMinute = loginPerMinute;
        this.logins = new TokenBuckets(loginPerMinute, System::nanoTime);
        this.anonymous = new TokenBuckets(anonymousPerMinute, System::nanoTime);
        this.reads = new TokenBuckets(readPerMinute, System::nanoTime);
        this.writes = new TokenBuckets(writePerMinute, System::nanoTime);
        this.chatReads = new TokenBuckets(chatReadPerMinute, System::nanoTime);
        this.chatWrites = new TokenBuckets(chatWritePerMinute, System::nanoTime);
    }

    /** @throws TooManyRequestsException when the client has to wait */
    public void check(HttpServletRequest request) {
        String path = pathOf(request);
        if (!enabled || UNLIMITED.contains(path)) {
            return;
        }
        Duration wait = SENSITIVE.contains(path) ? takeLogin(request) : takeOther(request, path);
        if (!wait.isZero()) {
            long seconds = Math.max(1, wait.plusMillis(999).toSeconds());
            throw new TooManyRequestsException("Too many requests. Please try again in " + seconds
                    + (seconds == 1 ? " second" : " seconds"), Duration.ofSeconds(seconds));
        }
    }

    /** The count in memory comes first: it keeps most of an attack away from the database. */
    private Duration takeLogin(HttpServletRequest request) {
        String address = ClientAddress.of(request, addressHeader);
        Duration wait = logins.take(address);
        return wait.isZero() ? shared.take("login:" + Sha256.hex(address), loginPerMinute) : wait;
    }

    private Duration takeOther(HttpServletRequest request, String path) {
        Optional<Long> userId = userIdOf(request);
        if (userId.isEmpty()) {
            return anonymous.take(ClientAddress.of(request, addressHeader));
        }
        boolean reading = READING.contains(request.getMethod());
        // A busy chat must not keep anybody from working, nor the other way round
        TokenBuckets buckets = path.startsWith(CHAT) ? reading ? chatReads : chatWrites : reading ? reads : writes;
        Duration wait = buckets.take(userId.get().toString());
        if (!wait.isZero()) {
            MDC.put(RequestLoggingFilter.USER_ID, userId.get().toString());
        }
        return wait;
    }

    /** From the signed token alone, so that a refused request costs no database call. */
    private Optional<Long> userIdOf(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        return header == null || !header.startsWith(BEARER) ? Optional.empty()
                : jwtService.readUserId(header.substring(BEARER.length()).trim());
    }

    /** Decoded like the controllers see it, so that /auth/%6Cogin is not a way around the limit. */
    private static String pathOf(HttpServletRequest request) {
        String info = request.getPathInfo();
        return request.getServletPath() + (info == null ? "" : info);
    }
}
