package com.ebank.auth.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

    @ParameterizedTest
    @ValueSource(strings = {"Str0ng-Passw0rd!", "Abcdefgh1#", "Ünïcødé-Pass9"})
    void acceptsStrongPasswords(String password) {
        assertThat(PasswordPolicy.violation(password)).isNull();
    }

    @ParameterizedTest
    @CsvSource({
            "Short1!a, at least 10",
            "alllowercase1!, upper-case",
            "ALLUPPERCASE1!, lower-case",
            "NoDigitsHere!!, digit",
            "NoSymbols12345, symbol",
            "' Spaced1!Pass', whitespace"
    })
    void rejectsWeakPasswordsWithAReason(String password, String reason) {
        assertThat(PasswordPolicy.violation(password)).contains(reason);
    }

    @org.junit.jupiter.api.Test
    void rejectsPasswordsLongerThanBcryptCanHash() {
        assertThat(PasswordPolicy.violation("Aa1!" + "x".repeat(69))).contains("72 bytes");
    }
}
