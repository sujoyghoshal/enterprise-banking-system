package com.ebank.auth.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Loads the RS256 signing key from configuration (never from the code base). */
@Component
public class JwtKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtKeyProvider.class);

    private final RSAKey rsaKey;

    public JwtKeyProvider(JwtProperties props) {
        this.rsaKey = load(props);
    }

    public RSAKey signingKey() {
        return rsaKey;
    }

    public RSAPublicKey publicKey() {
        try {
            return rsaKey.toRSAPublicKey();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Public part only, safe to publish at /.well-known/jwks.json. */
    public JWKSet publicJwkSet() {
        return new JWKSet(rsaKey.toPublicJWK());
    }

    private static RSAKey load(JwtProperties props) {
        try {
            String pem = props.privateKey();
            if (!StringUtils.hasText(pem) && StringUtils.hasText(props.privateKeyPath())) {
                pem = Files.readString(Path.of(props.privateKeyPath()));
            }
            KeyPair pair;
            if (StringUtils.hasText(pem)) {
                pair = fromPkcs8Pem(pem);
            } else if (props.allowEphemeralKey()) {
                log.warn("No JWT signing key configured (JWT_PRIVATE_KEY / JWT_PRIVATE_KEY_PATH). Using an EPHEMERAL "
                        + "dev key: all tokens become invalid when the service restarts. Never use this in production.");
                KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
                gen.initialize(2048);
                pair = gen.generateKeyPair();
            } else {
                throw new IllegalStateException("JWT signing key is not configured. Set JWT_PRIVATE_KEY or JWT_PRIVATE_KEY_PATH.");
            }
            RSAKey key = new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey(pair.getPrivate())
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .keyIDFromThumbprint()
                    .build();
            if (((RSAPublicKey) pair.getPublic()).getModulus().bitLength() < 2048) {
                throw new IllegalStateException("JWT signing key must be at least 2048 bits");
            }
            return key;
        } catch (IOException | GeneralSecurityException | JOSEException e) {
            throw new IllegalStateException("Could not load the JWT signing key", e);
        }
    }

    static KeyPair fromPkcs8Pem(String pem) throws GeneralSecurityException {
        if (pem.contains("BEGIN RSA PRIVATE KEY")) {
            throw new IllegalStateException("Key must be PKCS#8 ('BEGIN PRIVATE KEY'). Convert with: "
                    + "openssl pkcs8 -topk8 -nocrypt -in key.pem -out key-pkcs8.pem");
        }
        String base64 = pem.replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "").replaceAll("\\s", "");
        KeyFactory kf = KeyFactory.getInstance("RSA");
        RSAPrivateCrtKey priv = (RSAPrivateCrtKey) kf.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
        RSAPublicKey pub = (RSAPublicKey) kf.generatePublic(new RSAPublicKeySpec(priv.getModulus(), priv.getPublicExponent()));
        return new KeyPair(pub, priv);
    }
}
