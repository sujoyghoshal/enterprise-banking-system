package com.ebank.auth.ratelimit;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Per-client-IP limit for the unauthenticated auth endpoints (login, register, refresh). */
@ConfigurationProperties(prefix = "ebank.rate-limit.auth")
public record RateLimitProperties(Boolean enabled, Integer maxRequests, Duration window) {

    public RateLimitProperties {
        enabled = enabled == null || enabled;
        maxRequests = maxRequests == null ? 10 : maxRequests;
        window = window == null ? Duration.ofMinutes(1) : window;
    }
}
