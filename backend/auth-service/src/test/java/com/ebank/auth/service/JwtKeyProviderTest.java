package com.ebank.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ebank.auth.config.JwtKeyProvider;
import com.ebank.auth.config.JwtProperties;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class JwtKeyProviderTest {

    @Test
    void loadsPkcs8PemAndPublishesOnlyThePublicKey() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        var pair = gen.generateKeyPair();
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(pair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";

        JwtKeyProvider provider = new JwtKeyProvider(new JwtProperties(pem, null, Duration.ofMinutes(15), Duration.ofDays(7), false));

        assertThat(provider.publicKey()).isEqualTo(pair.getPublic());
        String jwks = provider.publicJwkSet().toString();
        assertThat(jwks).contains("\"kty\":\"RSA\"").contains("\"n\"").doesNotContain("\"d\"").doesNotContain("\"p\"");
    }

    @Test
    void refusesToStartWithoutAKeyUnlessEphemeralKeysAreAllowed() {
        assertThatThrownBy(() -> new JwtKeyProvider(new JwtProperties(null, null, null, null, false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not configured");
        assertThat(new JwtKeyProvider(new JwtProperties(null, null, null, null, true)).publicKey()).isNotNull();
    }
}
