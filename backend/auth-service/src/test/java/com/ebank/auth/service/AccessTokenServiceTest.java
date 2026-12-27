package com.ebank.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ebank.auth.config.JwtKeyProvider;
import com.ebank.auth.config.JwtProperties;
import com.ebank.auth.domain.Role;
import com.ebank.auth.domain.User;
import com.ebank.common.config.EbankCommonProperties;
import com.ebank.common.security.TokenValidators;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

class AccessTokenServiceTest {

    private final JwtProperties props = new JwtProperties(null, null, Duration.ofMinutes(15), Duration.ofDays(7), true);
    private final EbankCommonProperties common = new EbankCommonProperties(List.of(), "ebank-auth-service", "ebank-api");
    private final JwtKeyProvider keys = new JwtKeyProvider(props);
    private final User user = new User("asha@example.com", "$2a$hash", "Asha Rao", null, Role.CUSTOMER);

    private NimbusJwtDecoder decoderFor(JwtKeyProvider k, String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(k.publicKey()).build();
        decoder.setJwtValidator(TokenValidators.issuerAndAudience("ebank-auth-service", audience));
        return decoder;
    }

    @Test
    void issuesSignedRs256TokenWithIdentityAndRoleClaims() {
        AccessTokenService service = new AccessTokenService(keys, props, common, Clock.systemUTC());

        Jwt jwt = decoderFor(keys, "ebank-api").decode(service.issue(user));

        assertThat(jwt.getHeaders()).containsEntry("alg", "RS256").containsKey("kid");
        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo("asha@example.com");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(jwt.getAudience()).containsExactly("ebank-api");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void tokensFromAnotherKeyOrForAnotherAudienceAreRejected() {
        String token = new AccessTokenService(keys, props, common, Clock.systemUTC()).issue(user);

        JwtKeyProvider otherKey = new JwtKeyProvider(props);
        assertThatThrownBy(() -> decoderFor(otherKey, "ebank-api").decode(token)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> decoderFor(keys, "another-api").decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokensAreRejected() {
        Clock past = Clock.fixed(Instant.now().minus(Duration.ofHours(2)), ZoneOffset.UTC);
        String token = new AccessTokenService(keys, props, common, past).issue(user);

        assertThatThrownBy(() -> decoderFor(keys, "ebank-api").decode(token)).isInstanceOf(JwtException.class);
    }
}
