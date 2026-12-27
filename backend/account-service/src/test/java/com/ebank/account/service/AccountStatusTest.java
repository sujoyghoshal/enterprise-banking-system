package com.ebank.account.service;

import static com.ebank.account.domain.AccountStatus.ACTIVE;
import static com.ebank.account.domain.AccountStatus.INACTIVE;
import static com.ebank.account.domain.AccountStatus.PENDING_APPROVAL;
import static com.ebank.account.domain.AccountStatus.REJECTED;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AccountStatusTest {

    @Test
    void allowedTransitions() {
        assertThat(PENDING_APPROVAL.allowedNext()).containsExactlyInAnyOrder(ACTIVE, REJECTED);
        assertThat(ACTIVE.allowedNext()).containsExactly(INACTIVE);
        assertThat(INACTIVE.allowedNext()).containsExactly(ACTIVE);
        assertThat(REJECTED.allowedNext()).isEmpty();
    }

    @Test
    void rejectingOrDeactivatingNeedsAReason() {
        assertThat(REJECTED.requiresReason()).isTrue();
        assertThat(INACTIVE.requiresReason()).isTrue();
        assertThat(ACTIVE.requiresReason()).isFalse();
    }
}
