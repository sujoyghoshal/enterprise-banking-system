package com.ebank.auth.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param privateKey         RSA private key, PKCS#8 PEM text (env JWT_PRIVATE_KEY). Preferred in containers.
 * @param privateKeyPath     path to the same PEM file (env JWT_PRIVATE_KEY_PATH)
 * @param accessTokenTtl     access token lifetime (short: they cannot be revoked before expiry)
 * @param refreshTokenTtl    refresh token lifetime
 * @param allowEphemeralKey  dev only: generate a throw-away key when none is configured (tokens die on restart)
 */
@ConfigurationProperties(prefix = "ebank.jwt")
public record JwtProperties(String privateKey, String privateKeyPath, Duration accessTokenTtl, Duration refreshTokenTtl,
                            boolean allowEphemeralKey) {

    public JwtProperties {
        accessTokenTtl = accessTokenTtl == null ? Duration.ofMinutes(15) : accessTokenTtl;
        refreshTokenTtl = refreshTokenTtl == null ? Duration.ofDays(7) : refreshTokenTtl;
    }
}
