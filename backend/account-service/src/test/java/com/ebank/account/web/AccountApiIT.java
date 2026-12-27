package com.ebank.account.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ebank.account.domain.AccountStatus;
import com.ebank.account.repository.AccountStatusHistoryRepository;
import com.ebank.account.service.AccountNumberGenerator;
import com.ebank.account.support.MySqlIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "ebank.auth.jwks-uri=http://127.0.0.1:1/.well-known/jwks.json", // never called: tokens are mocked here
        "ebank.accounts.max-per-customer=2",
        "logging.structured.format.console="
})
class AccountApiIT extends MySqlIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountStatusHistoryRepository history;

    private static RequestPostProcessor user(UUID id, String role) {
        return jwt().jwt(j -> j.subject(id.toString()).claim("email", role.toLowerCase() + "@example.com")
                        .claim("name", "Asha Rao").claim("roles", java.util.List.of(role)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private JsonNode open(UUID customer, String type) throws Exception {
        String body = mvc.perform(post("/api/v1/accounts").with(user(customer, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountType\":\"" + type + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private org.springframework.test.web.servlet.ResultActions setStatus(UUID admin, String accountId, Object body)
            throws Exception {
        return mvc.perform(patch("/api/v1/admin/accounts/" + accountId + "/status").with(user(admin, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    @Test
    void customerOpensAccount_adminApproves_ownerSeesBalance() throws Exception {
        UUID customer = UUID.randomUUID();
        UUID admin = UUID.randomUUID();

        JsonNode acc = open(customer, "SAVINGS");
        String id = acc.get("id").asText();
        assertThat(acc.get("status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(acc.get("balance").asText()).isEqualTo("0.00");
        assertThat(acc.get("holderName").asText()).isEqualTo("Asha Rao");
        assertThat(AccountNumberGenerator.isValid(acc.get("accountNumber").asText())).isTrue();

        mvc.perform(get("/api/v1/admin/accounts").param("status", "PENDING_APPROVAL").param("customerId", customer.toString())
                        .with(user(admin, "ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(id));

        setStatus(admin, id, Map.of("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.approvedAt").isNotEmpty());

        mvc.perform(get("/api/v1/accounts/" + id + "/balance").with(user(customer, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableBalance").value("0.00"))
                .andExpect(jsonPath("$.currency").value("INR"));
        mvc.perform(get("/api/v1/accounts").with(user(customer, "CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));

        assertThat(history.findAll()).filteredOn(h -> h.getAccountId().toString().equals(id))
                .extracting(h -> h.getToStatus()).containsExactlyInAnyOrder(AccountStatus.PENDING_APPROVAL, AccountStatus.ACTIVE);
    }

    @Test
    void otherCustomersGet404AndCustomersCannotUseAdminEndpoints() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();
        String id = open(owner, "CURRENT").get("id").asText();

        mvc.perform(get("/api/v1/accounts/" + id).with(user(intruder, "CUSTOMER")))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        mvc.perform(get("/api/v1/accounts/" + id + "/balance").with(user(intruder, "CUSTOMER")))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/admin/accounts/" + id + "/status").with(user(owner, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/accounts").with(user(owner, "CUSTOMER"))).andExpect(status().isForbidden());
    }

    @Test
    void adminsCannotOpenAccountsForThemselves() throws Exception {
        mvc.perform(post("/api/v1/accounts").with(user(UUID.randomUUID(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountType\":\"SAVINGS\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void statusRulesAreEnforced() throws Exception {
        UUID admin = UUID.randomUUID();
        String id = open(UUID.randomUUID(), "SAVINGS").get("id").asText();

        setStatus(admin, id, Map.of("status", "INACTIVE", "reason", "x"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        setStatus(admin, id, Map.of("status", "REJECTED"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("REASON_REQUIRED"));
        setStatus(admin, id, Map.of("status", "REJECTED", "reason", "KYC documents missing"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statusReason").value("KYC documents missing"));
        setStatus(admin, id, Map.of("status", "ACTIVE"))
                .andExpect(status().isUnprocessableEntity());
        setStatus(admin, UUID.randomUUID().toString(), Map.of("status", "ACTIVE"))
                .andExpect(status().isNotFound());
    }

    @Test
    void accountLimitAndValidation() throws Exception {
        UUID customer = UUID.randomUUID();
        open(customer, "SAVINGS");
        open(customer, "CURRENT");
        mvc.perform(post("/api/v1/accounts").with(user(customer, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountType\":\"SAVINGS\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LIMIT_REACHED"));

        mvc.perform(post("/api/v1/accounts").with(user(UUID.randomUUID(), "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("accountType"));
        mvc.perform(post("/api/v1/accounts").with(user(UUID.randomUUID(), "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountType\":\"GOLD\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/accounts/not-a-uuid").with(user(UUID.randomUUID(), "CUSTOMER")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/accounts").param("size", "1000").with(user(UUID.randomUUID(), "ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void corsAllowsOnlyConfiguredOrigins() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/v1/accounts")
                        .header("Origin", "http://localhost:5173").header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/v1/accounts")
                        .header("Origin", "http://evil.example").header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void requestsWithoutATokenAre401() throws Exception {
        mvc.perform(get("/api/v1/accounts")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
