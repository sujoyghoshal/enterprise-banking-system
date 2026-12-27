package com.ebank.account.dto;

import com.ebank.account.domain.AccountStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Approve (ACTIVE), reject (REJECTED), deactivate (INACTIVE) or reactivate (ACTIVE). */
public record UpdateAccountStatusRequest(@NotNull AccountStatus status, @Size(max = 255) String reason) {
}
