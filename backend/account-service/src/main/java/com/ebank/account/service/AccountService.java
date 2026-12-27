package com.ebank.account.service;

import com.ebank.account.domain.AccountStatus;
import com.ebank.account.dto.AccountResponse;
import com.ebank.account.dto.BalanceResponse;
import com.ebank.account.dto.CreateAccountRequest;
import com.ebank.account.dto.UpdateAccountStatusRequest;
import com.ebank.common.security.AuthenticatedUser;
import com.ebank.common.web.PageResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AccountService {

    AccountResponse openAccount(AuthenticatedUser customer, String holderName, CreateAccountRequest request);

    List<AccountResponse> myAccounts(AuthenticatedUser customer);

    AccountResponse getAccount(AuthenticatedUser caller, UUID accountId);

    BalanceResponse getBalance(AuthenticatedUser caller, UUID accountId);

    AccountResponse changeStatus(AuthenticatedUser admin, UUID accountId, UpdateAccountStatusRequest request);

    PageResponse<AccountResponse> search(AccountStatus status, UUID customerId, Pageable pageable);
}
