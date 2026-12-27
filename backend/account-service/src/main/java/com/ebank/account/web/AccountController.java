package com.ebank.account.web;

import com.ebank.account.dto.AccountResponse;
import com.ebank.account.dto.BalanceResponse;
import com.ebank.account.dto.CreateAccountRequest;
import com.ebank.account.service.AccountService;
import com.ebank.common.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
@Tag(name = "Accounts")
@SecurityRequirement(name = "bearerAuth")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Open a SAVINGS or CURRENT account (starts as PENDING_APPROVAL)")
    public ResponseEntity<AccountResponse> open(@Valid @RequestBody CreateAccountRequest request, Authentication auth) {
        String holderName = ((JwtAuthenticationToken) auth).getToken().getClaimAsString("name");
        AccountResponse created = accountService.openAccount(AuthenticatedUser.from(auth), holderName, request);
        return ResponseEntity.created(URI.create("/api/v1/accounts/" + created.id())).body(created);
    }

    @GetMapping
    @Operation(summary = "My accounts")
    public List<AccountResponse> mine(Authentication auth) {
        return accountService.myAccounts(AuthenticatedUser.from(auth));
    }

    @GetMapping("/{accountId}")
    @Operation(summary = "Account details (owner or admin)")
    public AccountResponse get(@PathVariable UUID accountId, Authentication auth) {
        return accountService.getAccount(AuthenticatedUser.from(auth), accountId);
    }

    @GetMapping("/{accountId}/balance")
    @Operation(summary = "Account balance (owner or admin)")
    public BalanceResponse balance(@PathVariable UUID accountId, Authentication auth) {
        return accountService.getBalance(AuthenticatedUser.from(auth), accountId);
    }
}
