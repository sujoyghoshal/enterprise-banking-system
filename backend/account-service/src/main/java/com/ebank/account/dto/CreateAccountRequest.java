package com.ebank.account.dto;

import com.ebank.account.domain.AccountType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAccountRequest(
        @NotNull AccountType accountType,
        @Size(max = 50) @Pattern(regexp = "^[\\p{L}\\p{N} .'-]*$", message = "may contain letters, digits, spaces, . ' and - only")
        String nickname) {
}
