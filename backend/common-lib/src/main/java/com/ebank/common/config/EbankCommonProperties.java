package com.ebank.common.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings shared by all services.
 *
 * @param corsAllowedOrigins exact browser origins allowed to call the API (no wildcards)
 * @param jwtIssuer          expected "iss" claim
 * @param jwtAudience        expected "aud" claim
 */
@ConfigurationProperties(prefix = "ebank")
public record EbankCommonProperties(List<String> corsAllowedOrigins, String jwtIssuer, String jwtAudience) {

    public EbankCommonProperties {
        corsAllowedOrigins = corsAllowedOrigins == null ? List.of() : List.copyOf(corsAllowedOrigins);
        jwtIssuer = jwtIssuer == null ? "ebank-auth-service" : jwtIssuer;
        jwtAudience = jwtAudience == null ? "ebank-api" : jwtAudience;
    }
}
