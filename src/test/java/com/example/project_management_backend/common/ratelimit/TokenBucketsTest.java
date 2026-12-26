package com.example.project_management_backend.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

class TokenBucketsTest {

    private final AtomicLong time = new AtomicLong(-5); // System.nanoTime may be negative
    private final TokenBuckets buckets = new TokenBuckets(60, time::get);

    private long allowed(String key, int requests) {
        return IntStream.range(0, requests).filter(i -> buckets.take(key).isZero()).count();
    }

    @Test
    void aMinuteOfRequestsAtOnceThenOneByOne() {
        assertThat(allowed("a", 100)).isEqualTo(60);
        assertThat(buckets.take("a")).isEqualTo(Duration.ofSeconds(1));
        assertThat(allowed("b", 1)).isEqualTo(1);

        time.addAndGet(Duration.ofSeconds(5).toNanos());
        assertThat(allowed("a", 100)).isEqualTo(5);
        time.addAndGet(Duration.ofHours(1).toNanos());
        assertThat(allowed("a", 100)).isEqualTo(60);
    }

    @Test
    void parallelRequestsAreAllCounted() {
        assertThat(IntStream.range(0, 5000).parallel().filter(i -> buckets.take("a").isZero()).count()).isEqualTo(60);
    }

    @Test
    void memoryStaysLimited() {
        for (int i = 0; i < 3 * TokenBuckets.MAX_KEYS; i++) {
            buckets.take("attacker" + i);
        }
        assertThat(buckets.size()).isLessThanOrEqualTo(TokenBuckets.MAX_KEYS);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "''              | 203.0.113.9          | 10.0.0.1",
        "X-Forwarded-For | 203.0.113.9          | 203.0.113.9",
        "X-Forwarded-For | 203.0.113.9, 1.1.1.1 | 203.0.113.9",
        "X-Forwarded-For | evil.example.com     | 10.0.0.1",
        "X-Forwarded-For |                      | 10.0.0.1",
        "X-Forwarded-For | 2001:db8:1:2:3:4:5:6 | 20010db800010002",
        "X-Forwarded-For | 2001:db8:1:2:ffff::  | 20010db800010002",
        "X-Forwarded-For | ::ffff:203.0.113.9   | 203.0.113.9",
        "X-Forwarded-For | :::::                | :::::"})
    void clientAddress(String header, String value, String expected) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        if (value != null) {
            request.addHeader("X-Forwarded-For", value);
        }
        assertThat(ClientAddress.of(request, header)).isEqualTo(expected);
    }
}
