package com.ebank.account.mapper;

import com.ebank.account.domain.BankAccount;
import com.ebank.account.dto.AccountResponse;
import com.ebank.account.dto.BalanceResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class AccountMapper {

    public AccountResponse toResponse(BankAccount a) {
        return new AccountResponse(a.getId(), a.getAccountNumber(), a.getCustomerId(), a.getHolderName(),
                a.getAccountType().name(), a.getStatus().name(), a.getCurrency(), money(a.getBalance()), a.getNickname(),
                a.getStatusReason(), a.getApprovedAt(), a.getCreatedAt(), a.getUpdatedAt());
    }

    public BalanceResponse toBalance(BankAccount a, Instant asOf) {
        return new BalanceResponse(a.getId(), a.getAccountNumber(), a.getCurrency(), money(a.getBalance()),
                a.getStatus().name(), asOf);
    }

    /** Display with 2 decimals; stored with 4. Banker's rounding avoids systematic bias. */
    static String money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_EVEN).toPlainString();
    }
}
