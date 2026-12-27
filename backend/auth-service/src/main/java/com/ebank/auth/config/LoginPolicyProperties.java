package com.ebank.auth.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Brute-force protection per account: lock after N consecutive failures. */
@ConfigurationProperties(prefix = "ebank.login")
public record LoginPolicyProperties(Integer maxFailedAttempts, Duration lockDuration) {

    public LoginPolicyProperties {
        maxFailedAttempts = maxFailedAttempts == null ? 5 : maxFailedAttempts;
        lockDuration = lockDuration == null ? Duration.ofMinutes(15) : lockDuration;
    }
}
