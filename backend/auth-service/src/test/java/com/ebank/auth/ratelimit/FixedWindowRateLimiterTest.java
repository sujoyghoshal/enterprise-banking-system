package com.ebank.auth.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class FixedWindowRateLimiterTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
    private final Clock clock = new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    };

    @Test
    void allowsUpToTheLimitThenAsksToRetryAfterTheWindow() {
        FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(3, Duration.ofMinutes(1), clock);

        assertThat(limiter.tryAcquire("ip-1")).isZero();
        assertThat(limiter.tryAcquire("ip-1")).isZero();
        assertThat(limiter.tryAcquire("ip-1")).isZero();
        assertThat(limiter.tryAcquire("ip-1")).isEqualTo(60);
        assertThat(limiter.tryAcquire("ip-2")).isZero(); // separate key

        now.set(now.get().plusSeconds(61));
        assertThat(limiter.tryAcquire("ip-1")).isZero();
    }
}
