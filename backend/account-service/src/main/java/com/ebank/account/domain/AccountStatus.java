package com.ebank.account.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Account lifecycle. Allowed transitions:
 * PENDING_APPROVAL → ACTIVE | REJECTED, ACTIVE → INACTIVE, INACTIVE → ACTIVE. REJECTED is final.
 */
public enum AccountStatus {
    PENDING_APPROVAL,
    ACTIVE,
    INACTIVE,
    REJECTED;

    public Set<AccountStatus> allowedNext() {
        return switch (this) {
            case PENDING_APPROVAL -> EnumSet.of(ACTIVE, REJECTED);
            case ACTIVE -> EnumSet.of(INACTIVE);
            case INACTIVE -> EnumSet.of(ACTIVE);
            case REJECTED -> EnumSet.noneOf(AccountStatus.class);
        };
    }

    public boolean canMoveTo(AccountStatus target) {
        return allowedNext().contains(target);
    }

    /** A reason is mandatory when refusing or freezing an account. */
    public boolean requiresReason() {
        return this == REJECTED || this == INACTIVE;
    }
}
