package com.ebank.auth.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ebank.auth.domain.RefreshToken;
import com.ebank.auth.repository.RefreshTokenRepository;
import com.ebank.auth.repository.UserRepository;
import com.ebank.auth.support.MySqlIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "ebank.jwt.allow-ephemeral-key=true",
        "ebank.jwt.private-key=", "ebank.jwt.private-key-path=",
        "ebank.rate-limit.auth.enabled=false",
        "ebank.bootstrap-admin.email=", "ebank.bootstrap-admin.password=",
        "logging.structured.format.console="
})
class AuthFlowIT extends MySqlIntegrationTest {

    private static final String PASSWORD = "Str0ng-Passw0rd!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired org.springframework.transaction.support.TransactionTemplate tx;

    private String uniqueEmail() {
        return "it-" + UUID.randomUUID() + "@example.com";
    }

    private ResultActions postJson(String uri, Object body, String bearer) throws Exception {
        var req = post(uri).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        if (bearer != null) {
            req.header("Authorization", "Bearer " + bearer);
        }
        return mvc.perform(req);
    }

    private JsonNode register(String email) throws Exception {
        String body = postJson("/api/v1/auth/register",
                java.util.Map.of("email", email, "password", PASSWORD, "fullName", "Asha Rao"), null)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private JsonNode login(String email, String password) throws Exception {
        String body = postJson("/api/v1/auth/login", java.util.Map.of("email", email, "password", password), null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    @Test
    void fullSessionLifecycle_registerLoginMeRefreshReuseLogout() throws Exception {
        String email = uniqueEmail();
        JsonNode registered = register(email);
        assertThat(registered.get("role").asText()).isEqualTo("CUSTOMER");
        assertThat(registered.has("password")).isFalse();
        assertThat(users.findByEmail(email).orElseThrow().getPasswordHash()).startsWith("$2").doesNotContain(PASSWORD);

        JsonNode tokens = login(email.toUpperCase(), PASSWORD);
        String access = tokens.get("accessToken").asText();
        String refresh1 = tokens.get("refreshToken").asText();
        assertThat(tokens.get("expiresIn").asLong()).isEqualTo(900);

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(header().exists("X-Request-Id"));

        // rotation: refresh1 -> refresh2
        JsonNode rotated = json.readTree(postJson("/api/v1/auth/refresh", java.util.Map.of("refreshToken", refresh1), null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String refresh2 = rotated.get("refreshToken").asText();
        assertThat(refresh2).isNotEqualTo(refresh1);

        // reusing refresh1 = theft signal: rejected AND the whole family (incl. refresh2) is revoked
        postJson("/api/v1/auth/refresh", java.util.Map.of("refreshToken", refresh1), null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSED"));
        postJson("/api/v1/auth/refresh", java.util.Map.of("refreshToken", refresh2), null)
                .andExpect(status().isUnauthorized());

        // new login, then logout revokes that session's refresh token
        JsonNode second = login(email, PASSWORD);
        postJson("/api/v1/auth/logout", java.util.Map.of("refreshToken", second.get("refreshToken").asText()),
                second.get("accessToken").asText())
                .andExpect(status().isNoContent());
        postJson("/api/v1/auth/refresh", java.util.Map.of("refreshToken", second.get("refreshToken").asText()), null)
                .andExpect(status().isUnauthorized());

        List<RefreshToken> stored = tx.execute(s -> refreshTokens.findAll().stream()
                .filter(t -> t.getUser().getEmail().equals(email)).toList());
        assertThat(stored).hasSize(3).allMatch(t -> t.getRevokedAt() != null);
    }

    @Test
    void duplicateEmailIsRejectedWith409() throws Exception {
        String email = uniqueEmail();
        register(email);
        postJson("/api/v1/auth/register", java.util.Map.of("email", email.toUpperCase(), "password", PASSWORD,
                "fullName", "Someone Else"), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void invalidInputReturnsFieldErrorsInProblemDetailFormat() throws Exception {
        postJson("/api/v1/auth/register", java.util.Map.of("email", "not-an-email", "password", "weak",
                "fullName", "X"), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("email")))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("password")))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("fullName")));
    }

    @Test
    void wrongPasswordIsAGeneric401() throws Exception {
        String email = uniqueEmail();
        register(email);
        postJson("/api/v1/auth/login", java.util.Map.of("email", email, "password", "Wrong-Passw0rd!"), null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void protectedEndpointsRequireAValidToken() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void jwksPublishesThePublicSigningKeyOnly() throws Exception {
        mvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].alg").value("RS256"))
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }
}
