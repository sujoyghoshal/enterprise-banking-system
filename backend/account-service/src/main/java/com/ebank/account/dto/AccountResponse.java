package com.ebank.account.dto;

import java.time.Instant;
import java.util.UUID;

/** Money is sent as a string ("1250.00") so JavaScript clients never round it through a float. */
public record AccountResponse(UUID id, String accountNumber, UUID customerId, String holderName, String accountType,
                              String status, String currency, String balance, String nickname, String statusReason,
                              Instant approvedAt, Instant createdAt, Instant updatedAt) {
}
