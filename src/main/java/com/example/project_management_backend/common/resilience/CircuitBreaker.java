package com.example.project_management_backend.common.resilience;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;

/**
 * Stops calling something that keeps failing, so that nobody waits for an answer that will not come. After some
 * failures in a row all calls are refused for a while. Then a single one is let through: if it works, everything goes
 * on as before, otherwise the next pause begins.
 */
@Slf4j
public class CircuitBreaker {

    private final String name;
    private final int maxFailures;
    private final Duration pause;
    private final Clock clock;
    private int failures;
    /** Null while calls are allowed. */
    private Instant pausedUntil;
    /** True while the result of the single call after a pause is awaited. */
    private boolean testing;

    public CircuitBreaker(String name, int maxFailures, Duration pause, Clock clock) {
        if (maxFailures < 1 || pause.isNegative() || pause.isZero()) {
            throw new IllegalArgumentException("Circuit breaker " + name + " needs at least 1 failure and a pause");
        }
        this.name = name;
        this.maxFailures = maxFailures;
        this.pause = pause;
        this.clock = clock;
    }

    /** @return how long calls are still refused; empty when one may be tried */
    public synchronized Optional<Duration> pausedFor() {
        Instant now = clock.instant();
        return pausedUntil == null || !now.isBefore(pausedUntil) ? Optional.empty()
                : Optional.of(Duration.between(now, pausedUntil));
    }

    /** Ask before every call, and report how it went with {@link #succeeded} or {@link #failed}. */
    public synchronized boolean tryStart() {
        if (pausedUntil == null) {
            return true;
        }
        if (pausedFor().isPresent()) {
            return false;
        }
        // This call is the test. Everybody else waits for its result, or for another pause if it never reports one.
        pausedUntil = clock.instant().plus(pause);
        testing = true;
        log.info("Circuit breaker {}: trying again", name);
        return true;
    }

    public synchronized void succeeded() {
        if (pausedUntil != null) {
            log.info("Circuit breaker {}: closed, it works again", name);
        }
        failures = 0;
        pausedUntil = null;
        testing = false;
    }

    public synchronized void failed() {
        if (pausedUntil != null && !testing) {
            return; // this call began before the pause and says nothing new
        }
        failures++;
        if (failures >= maxFailures) {
            pausedUntil = clock.instant().plus(pause);
            testing = false;
            log.warn("Circuit breaker {}: open after {} failures in a row, next try in {} s",
                    name, failures, pause.toSeconds());
        }
    }
}
