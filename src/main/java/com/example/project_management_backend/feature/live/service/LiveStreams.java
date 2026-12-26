package com.example.project_management_backend.feature.live.service;

import com.example.project_management_backend.common.exception.ServiceUnavailableException;
import com.example.project_management_backend.common.exception.TooManyRequestsException;
import com.example.project_management_backend.feature.live.dto.LiveChange;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** The open streams of this instance. Sending never blocks the caller. */
@Slf4j
@Component
public class LiveStreams {

    private static final int MAX_STREAMS = 500;
    /** One per browser tab. */
    private static final int MAX_STREAMS_PER_USER = 20;
    /** A client that is this far behind is cut off. It connects again and loads everything. */
    private static final int MAX_WAITING = 1000;

    private final Set<Client> clients = ConcurrentHashMap.newKeySet();
    /** A client uses one thread at most, and only while something is sent to it. */
    private final ExecutorService sender;
    private final Duration lifetime;

    public LiveStreams(@Value("${app.live.stream-lifetime}") Duration lifetime,
            @Value("${app.threads.live}") int threads) {
        this.lifetime = lifetime;
        this.sender = newSender(threads);
    }

    /** Each client is in the queue once at most, so {@link #MAX_STREAMS} also limits its length. */
    private static ExecutorService newSender(int threads) {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(threads, threads, 1, TimeUnit.MINUTES,
                new LinkedBlockingQueue<>(), task -> {
                    Thread thread = new Thread(task, "live-sender");
                    thread.setDaemon(true);
                    return thread;
                });
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    private record Client(Long userId, SseEmitter emitter, Instant end, Outbox outbox) {
    }

    /** What still has to be sent to a client. Guarded by itself. */
    private static final class Outbox {
        private final Queue<SseEmitter.SseEventBuilder> events = new ArrayDeque<>();
        private boolean sending;
        private boolean closed;
    }

    /** Without timeout: {@link #closeExpired} ends it, which the client does not see as an error. */
    public synchronized SseEmitter open(Long userId) {
        if (clients.size() >= MAX_STREAMS) {
            log.warn("Live stream refused, all {} are in use: userId={}", MAX_STREAMS, userId);
            throw new ServiceUnavailableException("Live updates are busy right now. Please try again in a moment.");
        }
        if (clients.stream().filter(c -> c.userId().equals(userId)).count() >= MAX_STREAMS_PER_USER) {
            throw new TooManyRequestsException("Too many open live streams. Close some tabs.");
        }
        SseEmitter emitter = new SseEmitter(0L);
        Client client = new Client(userId, emitter, Instant.now().plus(lifetime), new Outbox());
        emitter.onCompletion(() -> clients.remove(client));
        emitter.onError(e -> clients.remove(client));
        clients.add(client);
        return emitter;
    }

    public boolean isEmpty() {
        return clients.isEmpty();
    }

    public Set<Long> userIds() {
        return clients.stream().map(Client::userId).collect(Collectors.toSet());
    }

    /** From now on no change is missed, so the client loads its data now. */
    public void sendReady() {
        clients.forEach(c -> send(c, ready()));
    }

    public void sendReady(SseEmitter emitter) {
        clients.stream().filter(c -> c.emitter() == emitter).forEach(c -> send(c, ready()));
    }

    private static SseEmitter.SseEventBuilder ready() {
        return SseEmitter.event().name("ready").data(Map.of(), MediaType.APPLICATION_JSON);
    }

    /**
     * Keeps the connections open and sends changes.
     *
     * @param changes by user; a user who is missing is disconnected
     * @param asked the users the changes were looked up for; others connected meanwhile and are left alone
     */
    public void send(Map<Long, Set<LiveChange>> changes, Set<Long> asked, boolean ping) {
        for (Client client : clients) {
            Set<LiveChange> own = changes.get(client.userId());
            if (own != null) {
                own.forEach(c -> send(client,
                        SseEmitter.event().name("change").data(c, MediaType.APPLICATION_JSON)));
                if (ping) {
                    send(client, SseEmitter.event().comment("ping"));
                }
            } else if (asked.contains(client.userId())) {
                log.info("Live stream closed, the user may not sign in any more: userId={}", client.userId());
                close(client);
            }
        }
    }

    public void closeExpired() {
        Instant now = Instant.now();
        clients.stream().filter(c -> c.end().isBefore(now)).forEach(this::close);
    }

    public void closeAll() {
        clients.forEach(this::close);
    }

    private void close(Client client) {
        clients.remove(client);
        synchronized (client.outbox()) {
            client.outbox().closed = true;
            startSending(client);
        }
    }

    private void send(Client client, SseEmitter.SseEventBuilder event) {
        Outbox outbox = client.outbox();
        synchronized (outbox) {
            if (outbox.events.size() >= MAX_WAITING) {
                log.warn("Live stream closed, the client is too slow: userId={}", client.userId());
                outbox.events.clear();
                close(client);
            } else if (!outbox.closed) {
                outbox.events.add(event);
                startSending(client);
            }
        }
    }

    private void startSending(Client client) {
        if (!client.outbox().sending) {
            client.outbox().sending = true;
            sender.execute(() -> sendWaiting(client));
        }
    }

    private void sendWaiting(Client client) {
        Outbox outbox = client.outbox();
        try {
            while (true) {
                SseEmitter.SseEventBuilder event;
                synchronized (outbox) {
                    event = outbox.events.poll();
                    if (event == null) {
                        outbox.sending = false;
                        if (!outbox.closed) {
                            return;
                        }
                    }
                }
                if (event == null) {
                    client.emitter().complete();
                    return;
                }
                client.emitter().send(event);
            }
        } catch (IOException | IllegalStateException e) {
            clients.remove(client); // the browser has gone; Tomcat ends the request
        }
    }
}
