package com.ebank.auth.validation;

import java.nio.charset.StandardCharsets;

/** 10–72 characters (BCrypt reads at most 72 bytes), with upper case, lower case, a digit and a symbol. */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    /** Returns null when the password is acceptable, otherwise a human-readable reason. */
    public static String violation(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            return "must be at least " + MIN_LENGTH + " characters";
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return "must be at most " + MAX_BYTES + " bytes";
        }
        if (password.chars().noneMatch(Character::isUpperCase)) {
            return "must contain an upper-case letter";
        }
        if (password.chars().noneMatch(Character::isLowerCase)) {
            return "must contain a lower-case letter";
        }
        if (password.chars().noneMatch(Character::isDigit)) {
            return "must contain a digit";
        }
        if (password.chars().allMatch(Character::isLetterOrDigit)) {
            return "must contain a symbol";
        }
        if (!password.equals(password.strip())) {
            return "must not start or end with whitespace";
        }
        return null;
    }
}
