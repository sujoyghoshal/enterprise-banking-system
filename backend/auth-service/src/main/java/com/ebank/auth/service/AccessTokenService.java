package com.ebank.auth.service;

import com.ebank.auth.config.JwtKeyProvider;
import com.ebank.auth.config.JwtProperties;
import com.ebank.auth.domain.User;
import com.ebank.common.config.EbankCommonProperties;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

/** Issues short-lived RS256 access tokens. */
@Service
public class AccessTokenService {

    private final JwtEncoder encoder;
    private final String keyId;
    private final JwtProperties jwtProps;
    private final EbankCommonProperties common;
    private final Clock clock;

    public AccessTokenService(JwtKeyProvider keys, JwtProperties jwtProps, EbankCommonProperties common, Clock clock) {
        this.encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keys.signingKey())));
        this.keyId = keys.signingKey().getKeyID();
        this.jwtProps = jwtProps;
        this.common = common;
        this.clock = clock;
    }

    public String issue(User user) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(common.jwtIssuer())
                .audience(List.of(common.jwtAudience()))
                .subject(user.getId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(now.plus(jwtProps.accessTokenTtl()))
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("roles", List.of(user.getRole().name()))
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(keyId).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long accessTokenTtlSeconds() {
        return jwtProps.accessTokenTtl().toSeconds();
    }

    public long refreshTokenTtlSeconds() {
        return jwtProps.refreshTokenTtl().toSeconds();
    }
}
