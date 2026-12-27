package com.ebank.account.dto;

import java.time.Instant;
import java.util.UUID;

public record BalanceResponse(UUID accountId, String accountNumber, String currency, String availableBalance,
                              String status, Instant asOf) {
}
