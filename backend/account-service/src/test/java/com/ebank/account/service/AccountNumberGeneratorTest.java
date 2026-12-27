package com.ebank.account.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AccountNumberGeneratorTest {

    private final AccountNumberGenerator generator = new AccountNumberGenerator();

    @Test
    void generates12DigitNumbersWithBankPrefixAndValidLuhnCheckDigit() {
        for (int i = 0; i < 1_000; i++) {
            String number = generator.next();
            assertThat(number).hasSize(12).startsWith("50").containsOnlyDigits();
            assertThat(AccountNumberGenerator.isValid(number)).isTrue();
        }
    }

    @Test
    void detectsSingleDigitTypos() {
        String number = generator.next();
        char last = number.charAt(5);
        String typo = number.substring(0, 5) + (char) ('0' + ((last - '0' + 1) % 10)) + number.substring(6);
        assertThat(AccountNumberGenerator.isValid(typo)).isFalse();
    }

    @Test
    void luhnMatchesAKnownExample() {
        assertThat(AccountNumberGenerator.luhnCheckDigit("7992739871")).isEqualTo(3); // classic Luhn example
    }

    @Test
    void numbersAreVirtuallyUnique() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            seen.add(generator.next());
        }
        assertThat(seen).hasSizeGreaterThan(9_990); // 10^9 space; DB unique key + retry handle the rest
    }
}
