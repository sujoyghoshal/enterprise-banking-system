package com.ebank.account.service;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/**
 * 12-digit account numbers: bank prefix "50", 9 random digits, 1 Luhn check digit (catches typos when a customer
 * types an account number for a transfer in Phase 2). Uniqueness is guaranteed by the caller + a DB unique key.
 */
@Component
public class AccountNumberGenerator {

    static final String BANK_PREFIX = "50";
    private final SecureRandom random = new SecureRandom();

    public String next() {
        StringBuilder sb = new StringBuilder(BANK_PREFIX);
        for (int i = 0; i < 9; i++) {
            sb.append(random.nextInt(10));
        }
        return sb.append(luhnCheckDigit(sb)).toString();
    }

    static int luhnCheckDigit(CharSequence digits) {
        int sum = 0;
        boolean doubleIt = true; // rightmost payload digit is doubled when computing a check digit
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (doubleIt) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return (10 - (sum % 10)) % 10;
    }

    public static boolean isValid(String number) {
        if (number == null || !number.matches("\\d{12}")) {
            return false;
        }
        return luhnCheckDigit(number.substring(0, 11)) == number.charAt(11) - '0';
    }
}
