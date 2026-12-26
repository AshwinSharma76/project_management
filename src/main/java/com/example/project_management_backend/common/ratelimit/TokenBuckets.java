package com.example.project_management_backend.common.ratelimit;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;

/**
 * Counts the requests of each user or address in the memory of this instance. Everybody starts with the requests of
 * one minute and gets used ones back evenly, so a short burst is fine and nobody waits for a full minute.
 */
@Slf4j
class TokenBuckets {

    private static final long MINUTE = Duration.ofMinutes(1).toNanos();
    /** Limits the memory an attacker with many addresses can use. */
    static final int MAX_KEYS = 20_000;

    private final int perMinute;
    private final LongSupplier nanoTime;
    private final ConcurrentMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    /** @param delay for the last request; zero when it was allowed */
    private record Bucket(double left, long time, Duration delay) {
    }

    TokenBuckets(int perMinute, LongSupplier nanoTime) {
        if (perMinute < 1) {
            throw new IllegalArgumentException("A rate limit must allow at least 1 request per minute");
        }
        this.perMinute = perMinute;
        this.nanoTime = nanoTime;
    }

    /** @return zero when the request is allowed, otherwise the time until the next one is */
    Duration take(String key) {
        if (buckets.size() >= MAX_KEYS) {
            forgetIdle();
        }
        long now = nanoTime.getAsLong();
        return buckets.compute(key, (k, b) -> next(b, now)).delay();
    }

    private Bucket next(Bucket bucket, long now) {
        double left = bucket == null ? perMinute
                : Math.min(perMinute, bucket.left() + (double) (now - bucket.time()) * perMinute / MINUTE);
        return left >= 1 ? new Bucket(left - 1, now, Duration.ZERO)
                : new Bucket(left, now, Duration.ofNanos((long) Math.ceil((1 - left) * MINUTE / perMinute)));
    }

    /** After a minute without requests a bucket is full again, the same as a new one. */
    private synchronized void forgetIdle() {
        if (buckets.size() < MAX_KEYS) {
            return;
        }
        long now = nanoTime.getAsLong();
        buckets.values().removeIf(b -> now - b.time() >= MINUTE);
        if (buckets.size() > MAX_KEYS / 2) {
            log.warn("Rate limits start again: more than {} users or addresses within a minute", MAX_KEYS / 2);
            buckets.clear();
        }
    }

    int size() {
        return buckets.size();
    }
}
