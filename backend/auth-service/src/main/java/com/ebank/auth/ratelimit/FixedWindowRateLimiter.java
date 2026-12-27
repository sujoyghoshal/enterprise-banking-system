package com.ebank.auth.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Simple in-memory fixed-window limiter (single instance). Phase 4 replaces it with a Redis-backed limiter
 * shared by all instances behind the API gateway.
 */
public class FixedWindowRateLimiter {

    private static final int MAX_TRACKED_KEYS = 50_000;

    private record Window(long startMillis, int count) {
    }

    private final int maxRequests;
    private final long windowMillis;
    private final Clock clock;
    private final ConcurrentMap<String, Window> windows = new ConcurrentHashMap<>();

    public FixedWindowRateLimiter(int maxRequests, Duration window, Clock clock) {
        this.maxRequests = maxRequests;
        this.windowMillis = window.toMillis();
        this.clock = clock;
    }

    /** @return 0 when allowed, otherwise seconds until the window resets */
    public long tryAcquire(String key) {
        long now = clock.millis();
        if (windows.size() > MAX_TRACKED_KEYS) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMillis() >= windowMillis);
        }
        Window w = windows.compute(key, (k, old) -> old == null || now - old.startMillis() >= windowMillis
                ? new Window(now, 1) : new Window(old.startMillis(), old.count() + 1));
        if (w.count() <= maxRequests) {
            return 0;
        }
        return Math.max(1, (w.startMillis() + windowMillis - now + 999) / 1000);
    }
}
