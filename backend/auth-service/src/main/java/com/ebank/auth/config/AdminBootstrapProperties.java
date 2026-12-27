package com.ebank.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** First ADMIN account, created once at startup only when both values are set (env, never in code). */
@ConfigurationProperties(prefix = "ebank.bootstrap-admin")
public record AdminBootstrapProperties(String email, String password, String fullName) {
}
