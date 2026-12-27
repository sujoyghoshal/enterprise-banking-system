package com.ebank.account.service;

import com.ebank.account.config.AccountProperties;
import com.ebank.account.domain.AccountStatus;
import com.ebank.account.domain.AccountStatusHistory;
import com.ebank.account.domain.BankAccount;
import com.ebank.account.dto.AccountResponse;
import com.ebank.account.dto.BalanceResponse;
import com.ebank.account.dto.CreateAccountRequest;
import com.ebank.account.dto.UpdateAccountStatusRequest;
import com.ebank.account.mapper.AccountMapper;
import com.ebank.account.repository.AccountStatusHistoryRepository;
import com.ebank.account.repository.BankAccountRepository;
import com.ebank.common.error.BusinessRuleException;
import com.ebank.common.error.NotFoundException;
import com.ebank.common.security.AuthenticatedUser;
import com.ebank.common.web.PageResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AccountServiceImpl implements AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountServiceImpl.class);
    private static final int MAX_NUMBER_ATTEMPTS = 5;

    private final BankAccountRepository accounts;
    private final AccountStatusHistoryRepository history;
    private final AccountNumberGenerator numberGenerator;
    private final AccountMapper mapper;
    private final AccountProperties props;
    private final Clock clock;

    public AccountServiceImpl(BankAccountRepository accounts, AccountStatusHistoryRepository history,
                              AccountNumberGenerator numberGenerator, AccountMapper mapper, AccountProperties props,
                              Clock clock) {
        this.accounts = accounts;
        this.history = history;
        this.numberGenerator = numberGenerator;
        this.mapper = mapper;
        this.props = props;
        this.clock = clock;
    }

    @Override
    @Transactional
    public AccountResponse openAccount(AuthenticatedUser customer, String holderName, CreateAccountRequest request) {
        long held = accounts.countByCustomerIdAndStatusIn(customer.id(),
                EnumSet.of(AccountStatus.PENDING_APPROVAL, AccountStatus.ACTIVE, AccountStatus.INACTIVE));
        if (held >= props.maxPerCustomer()) {
            throw new BusinessRuleException("ACCOUNT_LIMIT_REACHED",
                    "A customer can hold at most " + props.maxPerCustomer() + " accounts");
        }
        Instant now = clock.instant();
        String nickname = StringUtils.hasText(request.nickname()) ? request.nickname().strip() : null;
        BankAccount account = new BankAccount(uniqueAccountNumber(), customer.id(),
                StringUtils.hasText(holderName) ? holderName : customer.email(), request.accountType(), nickname, now);
        accounts.saveAndFlush(account);
        history.save(new AccountStatusHistory(account.getId(), null, AccountStatus.PENDING_APPROVAL, customer.id(),
                "Account opening requested", now));
        log.info("Account opened, pending approval (accountId={}, customerId={}, type={})",
                account.getId(), customer.id(), account.getAccountType());
        return mapper.toResponse(account);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccountResponse> myAccounts(AuthenticatedUser customer) {
        return accounts.findByCustomerIdOrderByCreatedAtAsc(customer.id()).stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AccountResponse getAccount(AuthenticatedUser caller, UUID accountId) {
        return mapper.toResponse(visibleAccount(caller, accountId));
    }

    @Override
    @Transactional(readOnly = true)
    public BalanceResponse getBalance(AuthenticatedUser caller, UUID accountId) {
        return mapper.toBalance(visibleAccount(caller, accountId), clock.instant());
    }

    @Override
    @Transactional
    public AccountResponse changeStatus(AuthenticatedUser admin, UUID accountId, UpdateAccountStatusRequest request) {
        BankAccount account = accounts.findById(accountId).orElseThrow(AccountServiceImpl::notFound);
        AccountStatus from = account.getStatus();
        AccountStatus to = request.status();
        if (!from.canMoveTo(to)) {
            throw new BusinessRuleException("INVALID_STATUS_TRANSITION",
                    "Cannot change account status from " + from + " to " + to + ". Allowed: " + from.allowedNext());
        }
        String reason = StringUtils.hasText(request.reason()) ? request.reason().strip() : null;
        if (to.requiresReason() && reason == null) {
            throw new BusinessRuleException("REASON_REQUIRED", "A reason is required to set status " + to);
        }
        Instant now = clock.instant();
        account.changeStatus(to, reason, admin.id(), now);
        accounts.saveAndFlush(account); // @Version: a concurrent admin change fails with 409
        history.save(new AccountStatusHistory(account.getId(), from, to, admin.id(), reason, now));
        log.info("Account status changed (accountId={}, {} -> {}, adminId={})", accountId, from, to, admin.id());
        return mapper.toResponse(account);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AccountResponse> search(AccountStatus status, UUID customerId, Pageable pageable) {
        return PageResponse.of(accounts.search(status, customerId, pageable), mapper::toResponse);
    }

    /** Customers see only their own accounts; other ids look exactly like missing ones (no existence leak). */
    private BankAccount visibleAccount(AuthenticatedUser caller, UUID accountId) {
        BankAccount account = accounts.findById(accountId).orElseThrow(AccountServiceImpl::notFound);
        if (!caller.isAdmin() && !account.isOwnedBy(caller.id())) {
            log.warn("Blocked access to another customer's account (callerId={}, accountId={})", caller.id(), accountId);
            throw notFound();
        }
        return account;
    }

    private String uniqueAccountNumber() {
        for (int i = 0; i < MAX_NUMBER_ATTEMPTS; i++) {
            String candidate = numberGenerator.next();
            if (!accounts.existsByAccountNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique account number");
    }

    private static NotFoundException notFound() {
        return new NotFoundException("ACCOUNT_NOT_FOUND", "Account not found");
    }
}
