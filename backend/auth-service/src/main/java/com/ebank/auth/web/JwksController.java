package com.ebank.auth.web;

import com.ebank.auth.config.JwtKeyProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public signing key(s) so other services can verify tokens without sharing a secret. */
@RestController
@Tag(name = "Keys")
public class JwksController {

    private final JwtKeyProvider keys;

    public JwksController(JwtKeyProvider keys) {
        this.keys = keys;
    }

    @GetMapping("/.well-known/jwks.json")
    @Operation(summary = "JSON Web Key Set (public keys only)")
    public Map<String, Object> jwks() {
        return keys.publicJwkSet().toJSONObject(true);
    }
}
