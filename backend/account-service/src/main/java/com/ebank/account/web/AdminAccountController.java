package com.ebank.account.web;

import com.ebank.account.domain.AccountStatus;
import com.ebank.account.dto.AccountResponse;
import com.ebank.account.dto.UpdateAccountStatusRequest;
import com.ebank.account.service.AccountService;
import com.ebank.common.security.AuthenticatedUser;
import com.ebank.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
@Validated
@Tag(name = "Admin - Accounts")
@SecurityRequirement(name = "bearerAuth")
public class AdminAccountController {

    private final AccountService accountService;

    public AdminAccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PatchMapping("/{accountId}/status")
    @Operation(summary = "Approve, reject, deactivate or reactivate an account")
    public AccountResponse changeStatus(@PathVariable UUID accountId, @Valid @RequestBody UpdateAccountStatusRequest request,
                                        Authentication auth) {
        return accountService.changeStatus(AuthenticatedUser.from(auth), accountId, request);
    }

    @GetMapping
    @Operation(summary = "Search accounts, e.g. ?status=PENDING_APPROVAL for the approval queue")
    public PageResponse<AccountResponse> search(@RequestParam(required = false) AccountStatus status,
                                                @RequestParam(required = false) UUID customerId,
                                                @RequestParam(defaultValue = "0") @Min(0) int page,
                                                @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return accountService.search(status, customerId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt")));
    }
}
