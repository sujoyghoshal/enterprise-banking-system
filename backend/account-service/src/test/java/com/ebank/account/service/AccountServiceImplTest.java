package com.ebank.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ebank.account.config.AccountProperties;
import com.ebank.account.domain.AccountStatus;
import com.ebank.account.domain.AccountStatusHistory;
import com.ebank.account.domain.AccountType;
import com.ebank.account.domain.BankAccount;
import com.ebank.account.dto.AccountResponse;
import com.ebank.account.dto.CreateAccountRequest;
import com.ebank.account.dto.UpdateAccountStatusRequest;
import com.ebank.account.mapper.AccountMapper;
import com.ebank.account.repository.AccountStatusHistoryRepository;
import com.ebank.account.repository.BankAccountRepository;
import com.ebank.common.error.ApiException;
import com.ebank.common.error.BusinessRuleException;
import com.ebank.common.error.NotFoundException;
import com.ebank.common.security.AuthenticatedUser;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    @Mock BankAccountRepository accounts;
    @Mock AccountStatusHistoryRepository history;
    @Mock AccountNumberGenerator numbers;

    private AccountServiceImpl service;
    private final AuthenticatedUser customer = new AuthenticatedUser(UUID.randomUUID(), "asha@example.com", Set.of("CUSTOMER"));
    private final AuthenticatedUser otherCustomer = new AuthenticatedUser(UUID.randomUUID(), "ravi@example.com", Set.of("CUSTOMER"));
    private final AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), "admin@example.com", Set.of("ADMIN"));

    @BeforeEach
    void setUp() {
        service = new AccountServiceImpl(accounts, history, numbers, new AccountMapper(), new AccountProperties(2),
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(accounts.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(numbers.next()).thenReturn("500000000017");
    }

    private BankAccount account(AuthenticatedUser owner, AccountStatus status) {
        BankAccount a = new BankAccount("501234567897", owner.id(), "Asha Rao", AccountType.SAVINGS, null, NOW);
        if (status != AccountStatus.PENDING_APPROVAL) {
            if (status == AccountStatus.REJECTED) {
                a.changeStatus(AccountStatus.REJECTED, "kyc", admin.id(), NOW);
            } else {
                a.changeStatus(AccountStatus.ACTIVE, null, admin.id(), NOW);
                if (status == AccountStatus.INACTIVE) {
                    a.changeStatus(AccountStatus.INACTIVE, "fraud check", admin.id(), NOW);
                }
            }
        }
        when(accounts.findById(a.getId())).thenReturn(Optional.of(a));
        return a;
    }

    @Test
    void openAccountStartsPendingWithZeroBalanceAndAuditEntry() {
        AccountResponse created = service.openAccount(customer, "Asha Rao", new CreateAccountRequest(AccountType.SAVINGS, " Salary "));

        assertThat(created.status()).isEqualTo("PENDING_APPROVAL");
        assertThat(created.balance()).isEqualTo("0.00");
        assertThat(created.currency()).isEqualTo("INR");
        assertThat(created.nickname()).isEqualTo("Salary");
        assertThat(created.customerId()).isEqualTo(customer.id());
        ArgumentCaptor<AccountStatusHistory> audit = ArgumentCaptor.forClass(AccountStatusHistory.class);
        verify(history).save(audit.capture());
        assertThat(audit.getValue().getToStatus()).isEqualTo(AccountStatus.PENDING_APPROVAL);
    }

    @Test
    void retriesWhenAGeneratedNumberAlreadyExists() {
        when(numbers.next()).thenReturn("500000000017", "500000000025");
        when(accounts.existsByAccountNumber("500000000017")).thenReturn(true);

        AccountResponse created = service.openAccount(customer, "Asha Rao", new CreateAccountRequest(AccountType.CURRENT, null));

        assertThat(created.accountNumber()).isEqualTo("500000000025");
        verify(numbers, times(2)).next();
    }

    @Test
    void enforcesTheAccountLimitPerCustomer() {
        when(accounts.countByCustomerIdAndStatusIn(any(), any())).thenReturn(2L);

        assertThatThrownBy(() -> service.openAccount(customer, "Asha Rao", new CreateAccountRequest(AccountType.SAVINGS, null)))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("ACCOUNT_LIMIT_REACHED");
        verify(accounts, never()).saveAndFlush(any());
    }

    @Test
    void customersCannotSeeOtherCustomersAccountsButAdminsCan() {
        BankAccount a = account(customer, AccountStatus.ACTIVE);

        assertThat(service.getAccount(customer, a.getId()).id()).isEqualTo(a.getId());
        assertThat(service.getBalance(admin, a.getId()).availableBalance()).isEqualTo("0.00");
        assertThatThrownBy(() -> service.getAccount(otherCustomer, a.getId())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.getBalance(otherCustomer, a.getId())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void adminApprovalActivatesAndRecordsApprover() {
        BankAccount a = account(customer, AccountStatus.PENDING_APPROVAL);

        AccountResponse approved = service.changeStatus(admin, a.getId(), new UpdateAccountStatusRequest(AccountStatus.ACTIVE, null));

        assertThat(approved.status()).isEqualTo("ACTIVE");
        assertThat(a.getApprovedBy()).isEqualTo(admin.id());
        assertThat(a.getApprovedAt()).isEqualTo(NOW);
        verify(history).save(any(AccountStatusHistory.class));
    }

    @Test
    void invalidTransitionsAreRejected() {
        BankAccount rejected = account(customer, AccountStatus.REJECTED);

        assertThatThrownBy(() -> service.changeStatus(admin, rejected.getId(),
                new UpdateAccountStatusRequest(AccountStatus.ACTIVE, null)))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("INVALID_STATUS_TRANSITION");
    }

    @Test
    void deactivationRequiresAReason() {
        BankAccount a = account(customer, AccountStatus.ACTIVE);

        assertThatThrownBy(() -> service.changeStatus(admin, a.getId(), new UpdateAccountStatusRequest(AccountStatus.INACTIVE, "  ")))
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("REASON_REQUIRED");
        assertThat(service.changeStatus(admin, a.getId(), new UpdateAccountStatusRequest(AccountStatus.INACTIVE, "Suspicious activity"))
                .status()).isEqualTo("INACTIVE");
    }

    @Test
    void unknownAccountIsNotFound() {
        when(accounts.findById(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.changeStatus(admin, UUID.randomUUID(),
                new UpdateAccountStatusRequest(AccountStatus.ACTIVE, null))).isInstanceOf(NotFoundException.class);
    }
}
