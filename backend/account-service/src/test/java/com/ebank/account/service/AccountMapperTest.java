package com.ebank.account.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ebank.account.domain.AccountType;
import com.ebank.account.domain.BankAccount;
import com.ebank.account.mapper.AccountMapper;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountMapperTest {

    @Test
    void moneyIsAStringWithTwoDecimalsNeverAFloat() {
        BankAccount a = new BankAccount("501234567897", UUID.randomUUID(), "Asha", AccountType.SAVINGS, null, Instant.now());
        assertThat(new AccountMapper().toResponse(a).balance()).isEqualTo("0.00");
    }
}
